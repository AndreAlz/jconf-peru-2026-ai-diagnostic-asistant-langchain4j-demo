package pe.jconf.orders.exception;

public class PaymentRejectedException extends RuntimeException {

    public PaymentRejectedException(long orderId) {
        super("Pago rechazado para el pedido " + orderId);
    }
}
