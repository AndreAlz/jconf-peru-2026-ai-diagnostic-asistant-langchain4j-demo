package pe.jconf.ordersbff.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

@RestControllerAdvice
public class OrdersBffExceptionHandler {

    @ExceptionHandler(RestClientResponseException.class)
    public ResponseEntity<ProblemDetail> downstreamResponse(RestClientResponseException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.getStatusCode(),
                "orders-service respondió con HTTP " + exception.getStatusCode().value());
        problem.setTitle("Error de orders-service");
        return ResponseEntity.status(exception.getStatusCode()).body(problem);
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ProblemDetail> downstreamUnavailable(ResourceAccessException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "orders-service no está disponible");
        problem.setTitle("Servicio de pedidos no disponible");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }
}
