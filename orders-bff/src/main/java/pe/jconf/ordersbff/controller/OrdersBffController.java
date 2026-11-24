package pe.jconf.ordersbff.controller;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.jconf.ordersbff.dto.CreateOrderRequest;
import pe.jconf.ordersbff.dto.OrderDetailView;
import pe.jconf.ordersbff.dto.OrderView;
import pe.jconf.ordersbff.service.OrdersBffService;

@RestController
@RequestMapping("/api/bff/orders")
public class OrdersBffController {

    private final OrdersBffService ordersBffService;

    public OrdersBffController(OrdersBffService ordersBffService) {
        this.ordersBffService = ordersBffService;
    }

    @PostMapping
    public ResponseEntity<OrderView> create(@Valid @RequestBody CreateOrderRequest request) {
        OrderView order = ordersBffService.create(request.product(), request.quantity());
        return ResponseEntity.created(URI.create("/api/bff/orders/" + order.id())).body(order);
    }

    @GetMapping("/{id}")
    public OrderDetailView find(@PathVariable long id) {
        return ordersBffService.find(id);
    }

    @GetMapping
    public List<OrderView> list() {
        return ordersBffService.list();
    }
}
