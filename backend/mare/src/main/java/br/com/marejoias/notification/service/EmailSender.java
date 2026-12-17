package br.com.marejoias.notification.service;

public interface EmailSender {

    void sendHtmlEmail(String toEmail, String toName, String subject, String htmlContent);
}
