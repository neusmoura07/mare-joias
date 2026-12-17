package br.com.marejoias.notification.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

@Service
public class OrderNotificationService {

    private static final Logger log = LoggerFactory.getLogger(OrderNotificationService.class);
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

    private final EmailSender emailSender;
    private final OrderItemRepository orderItemRepository;
    private final String adminNotificationEmail;

    public OrderNotificationService(
            EmailSender emailSender,
            OrderItemRepository orderItemRepository,
            @Value("${api.email.admin-notification-email:}") String adminNotificationEmail) {
        this.emailSender = emailSender;
        this.orderItemRepository = orderItemRepository;
        this.adminNotificationEmail = adminNotificationEmail != null ? adminNotificationEmail.trim() : "";
    }

    public void notifyOrderPaid(Order order) {
        if (order == null || order.getId() == null) {
            return;
        }

        try {
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            String shortId = shortOrderId(order);

            if (order.getUser() != null && order.getUser().getEmail() != null && !order.getUser().getEmail().isBlank()) {
                String customerName = order.getUser().getName() != null ? order.getUser().getName() : "Cliente";
                String subject = "Pagamento confirmado — Pedido #" + shortId + " | Maré Joias";
                String html = buildCustomerPaidHtml(order, items, customerName, shortId);
                emailSender.sendHtmlEmail(order.getUser().getEmail(), customerName, subject, html);
            }

            if (!adminNotificationEmail.isBlank()) {
                String adminSubject = "Nova venda paga #" + shortId + " — Maré Joias";
                String adminHtml = buildAdminPaidHtml(order, items, shortId);
                emailSender.sendHtmlEmail(adminNotificationEmail, "Admin Maré Joias", adminSubject, adminHtml);
            }
        } catch (Exception e) {
            log.warn("Falha isolada ao notificar pagamento aprovado. orderId={} cause={}",
                    order.getId(), e.getClass().getSimpleName());
        }
    }

    public void notifyOrderShipped(Order order) {
        if (order == null || order.getId() == null || order.getUser() == null
                || order.getUser().getEmail() == null || order.getUser().getEmail().isBlank()) {
            return;
        }

        try {
            List<OrderItem> items = orderItemRepository.findByOrderId(order.getId());
            String shortId = shortOrderId(order);
            String customerName = order.getUser().getName() != null ? order.getUser().getName() : "Cliente";
            String subject = "Seu pedido #" + shortId + " saiu para entrega — Maré Joias";
            String html = buildCustomerShippedHtml(order, items, customerName, shortId);
            emailSender.sendHtmlEmail(order.getUser().getEmail(), customerName, subject, html);
        } catch (Exception e) {
            log.warn("Falha isolada ao notificar envio do pedido. orderId={} cause={}",
                    order.getId(), e.getClass().getSimpleName());
        }
    }

    private String buildCustomerPaidHtml(Order order, List<OrderItem> items, String customerName, String shortId) {
        return wrapLayout(
                "Pagamento confirmado",
                "<p>Olá, <strong>" + escape(customerName) + "</strong>!</p>"
                        + "<p>Recebemos a confirmação do seu pagamento para o pedido <strong>#" + escape(shortId) + "</strong>. "
                        + "Já estamos preparando suas joias com todo o cuidado.</p>"
                        + buildItemsListHtml(items)
                        + buildFinancialSummaryHtml(order)
                        + buildAddressHtml(order)
                        + "<p style=\"margin-top:20px;color:#555;\">Você pode acompanhar o status do seu pedido a qualquer momento em <strong>Minha Conta</strong> no site da Maré Joias.</p>"
        );
    }

    private String buildCustomerShippedHtml(Order order, List<OrderItem> items, String customerName, String shortId) {
        return wrapLayout(
                "Seu pedido está a caminho",
                "<p>Olá, <strong>" + escape(customerName) + "</strong>!</p>"
                        + "<p>Ótima notícia: o seu pedido <strong>#" + escape(shortId) + "</strong> foi enviado e logo chegará até você.</p>"
                        + buildItemsListHtml(items)
                        + buildAddressHtml(order)
                        + "<p style=\"margin-top:20px;color:#555;\">Qualquer dúvida, fale conosco pelo WhatsApp da Maré Joias.</p>"
        );
    }

    private String buildAdminPaidHtml(Order order, List<OrderItem> items, String shortId) {
        String customerName = (order.getUser() != null && order.getUser().getName() != null)
                ? order.getUser().getName() : "Cliente";
        String customerEmail = (order.getUser() != null && order.getUser().getEmail() != null)
                ? order.getUser().getEmail() : "-";

        return wrapLayout(
                "Nova venda paga #" + escape(shortId),
                "<p><strong>Cliente:</strong> " + escape(customerName) + " (" + escape(customerEmail) + ")</p>"
                        + buildItemsListHtml(items)
                        + buildFinancialSummaryHtml(order)
                        + buildAddressHtml(order)
                        + "<p style=\"margin-top:16px;\">Acesse <strong>Gestão de Vendas</strong> no painel Admin para acompanhar e atualizar o envio.</p>"
        );
    }

    private String buildItemsListHtml(List<OrderItem> items) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("<ul style=\"padding-left:18px;margin:16px 0;\">");
        for (OrderItem item : items) {
            sb.append("<li style=\"margin-bottom:6px;\">")
                    .append(item.getQuantity() != null ? item.getQuantity() : 1)
                    .append("x ")
                    .append(escape(item.getProductNameSnapshot()))
                    .append(" (Tam: ").append(escape(item.getSize()));
            if (item.getColor() != null && !item.getColor().isBlank()) {
                sb.append(" · Cor: ").append(escape(item.getColor()));
            }
            sb.append(") — ")
                    .append(formatCents(item.getUnitPriceCentsSnapshot()))
                    .append("</li>");
        }
        sb.append("</ul>");
        return sb.toString();
    }

    private String buildFinancialSummaryHtml(Order order) {
        int shipping = order.getShippingFeeCents() != null ? order.getShippingFeeCents() : 0;
        int discount = order.getDiscountCents() != null ? order.getDiscountCents() : 0;

        StringBuilder sb = new StringBuilder("<div style=\"background:#f8f7f4;padding:12px 16px;border-radius:6px;margin:16px 0;\">");
        if (discount > 0) {
            sb.append("<p style=\"margin:4px 0;\"><strong>Desconto");
            if (order.getCouponCode() != null && !order.getCouponCode().isBlank()) {
                sb.append(" (").append(escape(order.getCouponCode())).append(")");
            }
            sb.append(":</strong> -").append(formatCents(discount)).append("</p>");
        }
        sb.append("<p style=\"margin:4px 0;\"><strong>Frete:</strong> ")
                .append(shipping == 0 ? "Grátis" : formatCents(shipping))
                .append("</p>");
        sb.append("<p style=\"margin:6px 0 0;font-size:16px;\"><strong>Total: ")
                .append(formatCents(order.getTotalAmountCents()))
                .append("</strong></p></div>");
        return sb.toString();
    }

    private String buildAddressHtml(Order order) {
        if (order.getShippingAddress() == null || order.getShippingAddress().isBlank()) {
            return "";
        }
        return "<p style=\"margin:12px 0;\"><strong>Endereço de entrega:</strong> "
                + escape(order.getShippingAddress()) + "</p>";
    }

    private String wrapLayout(String heading, String bodyHtml) {
        return "<!DOCTYPE html><html lang=\"pt-BR\"><body style=\"font-family:Arial,sans-serif;color:#1e293b;line-height:1.6;margin:0;padding:24px;background:#f8fafc;\">"
                + "<div style=\"max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:8px;overflow:hidden;\">"
                + "<div style=\"background:#0f172a;color:#eab308;padding:20px 24px;letter-spacing:3px;font-weight:bold;font-size:20px;\">MARÉ JOIAS</div>"
                + "<div style=\"padding:24px;\"><h2 style=\"margin-top:0;color:#0f172a;\">" + heading + "</h2>"
                + bodyHtml
                + "</div></div></body></html>";
    }

    private String shortOrderId(Order order) {
        String raw = order.getId().toString();
        return raw.length() >= 8 ? raw.substring(0, 8).toUpperCase(Locale.ROOT) : raw;
    }

    private String formatCents(Integer cents) {
        int safe = cents != null ? cents : 0;
        return NumberFormat.getCurrencyInstance(PT_BR).format(safe / 100.0);
    }

    private String escape(String value) {
        return value != null ? HtmlUtils.htmlEscape(value, "UTF-8") : "";
    }
}
