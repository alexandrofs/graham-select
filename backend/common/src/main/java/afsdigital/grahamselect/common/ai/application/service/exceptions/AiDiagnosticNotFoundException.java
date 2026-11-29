package afsdigital.grahamselect.common.ai.application.service.exceptions;

/**
 * Thrown when a Kerno AI diagnostic does not exist or does not belong to the authenticated user.
 */
public class AiDiagnosticNotFoundException extends RuntimeException {

    public AiDiagnosticNotFoundException(String message) {
        super(message);
    }
}
