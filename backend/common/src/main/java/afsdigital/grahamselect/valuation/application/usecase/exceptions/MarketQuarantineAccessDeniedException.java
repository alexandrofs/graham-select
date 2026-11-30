package afsdigital.grahamselect.valuation.application.usecase.exceptions;

public class MarketQuarantineAccessDeniedException extends RuntimeException {

    public MarketQuarantineAccessDeniedException(String message) {
        super(message);
    }
}
