package pe.jconf.orders.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "management.logging.export.otlp.enabled=false",
        "management.tracing.export.otlp.enabled=false",
        "management.otlp.metrics.export.enabled=false"
})
@AutoConfigureMockMvc
@Testcontainers
class OrderControllerTest {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbcClient;

    @Test
    void createsAndFindsOrder() throws Exception {
        MvcResult created = mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"keyboard\",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();

        String location = created.getResponse().getHeader("Location");
        assertNotNull(location);
        mvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product").value("keyboard"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.events.length()").value(4))
                .andExpect(jsonPath("$.events[0].type").value("RECEIVED"))
                .andExpect(jsonPath("$.events[3].type").value("CONFIRMED"));

        mvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].product").value("keyboard"))
                .andExpect(jsonPath("$[0].createdAt").exists());
    }

    @Test
    void rejectsPayment() throws Exception {
        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"MacBookM1\",\"quantity\":1}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.title").value("Pago rechazado"));

        int productCount = jdbcClient.sql("SELECT count(*) FROM products WHERE normalized_name = 'macbookm1'")
                .query(Integer.class).single();
        assertEquals(0, productCount);
    }

    @Test
    void formerFailureProductCanBeOrdered() throws Exception {
        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"fail-payment\",\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void persistsOrdersEventsAndReusesProducts() throws Exception {
        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"Monitor\",\"quantity\":1}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product\":\"monitor\",\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.product").value("Monitor"));

        mvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].product").value("Monitor"))
                .andExpect(jsonPath("$[0].quantity").value(2));

        int productCount = jdbcClient.sql("SELECT count(*) FROM products WHERE normalized_name = 'monitor'")
                .query(Integer.class).single();
        int orderCount = jdbcClient.sql("""
                        SELECT count(*) FROM orders o JOIN products p ON p.id = o.product_id
                        WHERE p.normalized_name = 'monitor'
                        """).query(Integer.class).single();
        int eventCount = jdbcClient.sql("""
                        SELECT count(*) FROM order_events e
                        JOIN orders o ON o.id = e.order_id
                        JOIN products p ON p.id = o.product_id
                        WHERE p.normalized_name = 'monitor'
                        """).query(Integer.class).single();
        assertEquals(1, productCount);
        assertEquals(2, orderCount);
        assertEquals(8, eventCount);
    }
}
