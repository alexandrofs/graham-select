package afsdigital.grahamselect.common.gps.domain.exceptions;

/**
 * Exceção de domínio lançada quando entradas ou regras do GPS de Aporte são violadas.
 */
public class GpsValidationException extends RuntimeException {

    public GpsValidationException(String message) {
        super(message);
    }

    public GpsValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
