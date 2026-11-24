package pe.jconf.orders.repository;

import java.util.Locale;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import pe.jconf.orders.model.Product;

@Repository
public class ProductRepository {

    private final JdbcClient jdbcClient;

    public ProductRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Product findOrCreate(String productName) {
        String name = productName.trim();
        String normalizedName = name.toLowerCase(Locale.ROOT);
        jdbcClient.sql("""
                        INSERT INTO products (name, normalized_name)
                        VALUES (:name, :normalizedName)
                        ON CONFLICT (normalized_name) DO NOTHING
                        """)
                .param("name", name)
                .param("normalizedName", normalizedName)
                .update();

        return jdbcClient.sql("SELECT id, name FROM products WHERE normalized_name = :normalizedName")
                .param("normalizedName", normalizedName)
                .query((resultSet, rowNumber) -> new Product(resultSet.getLong("id"), resultSet.getString("name")))
                .single();
    }
}
