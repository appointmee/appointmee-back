package com.gg.turnlook.features.webhook;

/** Firma de webhook ausente o inválida: el evento se rechaza sin persistirse. */
public class WebhookFirmaInvalidaException extends RuntimeException {

    public WebhookFirmaInvalidaException() {
        super("Firma de webhook inválida");
    }
}
