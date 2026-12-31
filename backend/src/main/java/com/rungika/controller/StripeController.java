package com.rungika.controller;

import com.stripe.Stripe;
import com.rungika.config.PickupDirectory;
import com.rungika.config.Destination;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import com.rungika.entity.Order;
import com.rungika.service.OrderService;
import com.rungika.service.EmailService;
import com.rungika.Utils.EmailUtility;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping(value = "/api/v1/payment/")
public class StripeController {
    @Value("${stripe.secret.key}")
    String exchangeRateApiKey;

    @Value("${app.cancel-url}")
    String cancelUrl;

    @Value("${app.success-url}")
    String successUrl;

    @Value("${admin.seed.emails:}")
    String adminSeedEmails;

    @Autowired
    private OrderService orderService;

    @Autowired
    private EmailService emailService;

    @Autowired
    private PickupDirectory pickupDirectory;

    @GetMapping("/pickup-locations")
    public List<PickupDirectory.Location> locations() {
        return pickupDirectory.getLocations();
    }

    @PostMapping("/submit-details")
    public Map<String, String> submitPaymentDetails(@RequestBody CheckoutDetails checkoutDetails) throws StripeException {
        HashMap<String, Object> map = (HashMap<String, Object>) checkoutDetails.getTransferDetails();
        CheckoutPayment payment = new CheckoutPayment();
        long cents;
        try {
            cents = new BigDecimal(String.valueOf(map.get("amount"))).movePointRight(2).longValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid amount");
        }
        if (cents < 1000 || cents > 1000000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount outside transfer limits");
        }
        long feeCents = transferFeeCents(cents);
        payment.setAmount(cents + feeCents);
        payment.setCurrency((String) map.get("fromCurrency"));
        payment.setCancelUrl(cancelUrl);
        payment.setSuccessUrl(withSessionIdParam(successUrl));
        payment.setQuantity(1);
        payment.setName("Rungika transfer including fees");

        String currency = (String) map.get("toCurrency");
        Destination destination = Destination.resolve((String) map.get("destinationCountry"), currency);
        Map<String, String> metadata = new HashMap<>();
        metadata.put("transferCents", Long.toString(cents));
        metadata.put("destinationCountry", destination.name());
        metadata.put("receiveCurrency", currency);
        if ("Cash Pickup".equals(map.get("receiveMethod"))) {
            var location = pickupDirectory.require(destination, (String) map.get("pickupLocation"));
            metadata.put("pickupLocation", location.label());
        } else if ("Bank Transfer".equals(map.get("receiveMethod"))) {
            metadata.put("recipientBankName", destination.requireBank((String) map.get("recipientBankName")));
        } else {
            destination.requireLocalWalletCurrency(currency);
        }
        return handleRequest(payment, metadata);
    }

    private static long transferFeeCents(long cents) {
        // Round 5% to the nearest cent, with half cents rounded up.
        return (cents * 5 + 50) / 100;
    }

    @PostMapping("/submit")
    public Map<String, String> paymentWithCheckoutPage(@RequestBody CheckoutPayment payment) throws StripeException {
        return handleRequest(payment, Map.of());
    }

    public Map<String, String> handleRequest(CheckoutPayment payment, Map<String, String> metadata) throws StripeException {
        init(exchangeRateApiKey);
        SessionCreateParams params = SessionCreateParams.builder()
                .putAllMetadata(metadata)
                .addPaymentMethodType(SessionCreateParams.PaymentMethodType.CARD)
                .setMode(SessionCreateParams.Mode.PAYMENT).setSuccessUrl(payment.getSuccessUrl())
                .setCancelUrl(
                        payment.getCancelUrl())
                .addLineItem(
                        SessionCreateParams.LineItem.builder().setQuantity(payment.getQuantity())
                                .setPriceData(
                                        SessionCreateParams.LineItem.PriceData.builder()
                                                .setCurrency(payment.getCurrency()).setUnitAmount(payment.getAmount())
                                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData
                                                        .builder().setName(payment.getName()).build())
                                                .build())
                                .build())
                .build();

        Session session = Session.create(params);
        Map<String, String> responseData = new HashMap<>();
        responseData.put("id", session.getId());
        responseData.put("url", session.getUrl());
        return responseData;
    }

    @GetMapping("/session-status")
    public Map<String, String> getSessionStatus(@RequestParam String sessionId) throws StripeException {
        init(exchangeRateApiKey);
        Session session = Session.retrieve(sessionId);
        Map<String, String> responseData = new HashMap<>();
        responseData.put("id", session.getId());
        responseData.put("status", session.getStatus());
        responseData.put("paymentStatus", session.getPaymentStatus());
        responseData.put("customerEmail", session.getCustomerDetails() != null ? session.getCustomerDetails().getEmail() : null);
        return responseData;
    }

    @PostMapping("/confirm-payment")
    public Map<String, Object> confirmPayment(@RequestBody PaymentConfirmation confirmation) throws StripeException {
        init(exchangeRateApiKey);
        Session session = Session.retrieve(confirmation.getSessionId());

        Map<String, Object> responseData = new HashMap<>();

        // Only process if payment is actually paid
        if (!"paid".equals(session.getPaymentStatus())) {
            responseData.put("success", false);
            responseData.put("message", "Payment not completed.");
            return responseData;
        }

        try {
            // Create order
            Order order = new Order();
            order.setEmail(confirmation.getSenderEmail());
            order.setStatus("PENDING");
            order.setSessionId(confirmation.getSessionId());
            order.setTransactionTime(Instant.now());

            order.setSenderEmail(confirmation.getSenderEmail());
            order.setSenderFirstName(confirmation.getSenderFirstName());
            order.setSenderLastName(confirmation.getSenderLastName());
            order.setSenderPhone(confirmation.getSenderPhone());

            order.setRecipientEmail(confirmation.getRecipientEmail());
            order.setRecipientFirstName(confirmation.getRecipientFirstName());
            order.setRecipientLastName(confirmation.getRecipientLastName());
            order.setRecipientPhone(confirmation.getRecipientPhone());

            order.setAmount(confirmation.getAmount());
            order.setFromCurrency(confirmation.getFromCurrency());
            order.setConvertedAmount(confirmation.getConvertedAmount());
            var metadata = session.getMetadata();
            // Sessions created before the fee was introduced have no transferCents.
            if (metadata.containsKey("transferCents")) {
                long principal = Long.parseLong(metadata.get("transferCents"));
                long fee = transferFeeCents(principal);
                if (session.getAmountTotal() != principal + fee
                        || !session.getCurrency().equalsIgnoreCase(confirmation.getFromCurrency())
                        || BigDecimal.valueOf(confirmation.getAmount()).movePointRight(2).longValueExact() != principal) {
                    return Map.of("success", false, "message", "Transfer amount does not match checkout.");
                }
                order.setFeeCents(fee);
                order.setTotalCents(session.getAmountTotal());
            }
            String currency = confirmation.getToCurrency();
            Destination destination = Destination.resolve(confirmation.getDestinationCountry(), currency);
            String checkoutCurrency = metadata.getOrDefault("receiveCurrency", metadata.get("pickupCurrency"));
            if ((checkoutCurrency != null && !checkoutCurrency.equals(currency))
                    || !destination.name().equals(metadata.getOrDefault("destinationCountry", destination.name()))
                    || ("USD".equals(currency) && !metadata.containsKey("destinationCountry"))) {
                return Map.of("success", false, "message", "Destination does not match checkout.");
            }
            order.setDestinationCountry(destination.name());
            order.setToCurrency(currency);
            order.setReceiveMethod(confirmation.getReceiveMethod());
            String bank = metadata.get("recipientBankName");
            if (bank != null && (!"Bank Transfer".equals(confirmation.getReceiveMethod())
                    || !bank.equals(confirmation.getRecipientBankName()))) {
                return Map.of("success", false, "message", "Bank does not match checkout.");
            }
            String pickup = metadata.get("pickupLocation");
            if ("Cash Pickup".equals(confirmation.getReceiveMethod()) || pickup != null) {
                if (pickup == null || !"Cash Pickup".equals(confirmation.getReceiveMethod())) {
                    return Map.of("success", false, "message", "Pickup details do not match checkout.");
                }
                order.setDeliveryChannel("CASH_PICKUP");
                order.setPickupLocation(pickup);
            } else if ("Bank Transfer".equals(confirmation.getReceiveMethod())) {
                order.setRecipientBankName(destination.requireBank(confirmation.getRecipientBankName()));
                order.setRecipientAccountNumber(confirmation.getRecipientAccountNumber());
                order.setDeliveryChannel("BANK_TRANSFER");
            } else {
                destination.requireLocalWalletCurrency(currency);
                order.setDeliveryChannel("MOBILE_MONEY");
            }
            Order savedOrder = orderService.createOrder(order);
            long orderId = savedOrder.getOrderId();
            String instructions = "\n\nDestination: " + destination.name();
            if (savedOrder.getFeeCents() != null) {
                instructions += "\nFees: " + BigDecimal.valueOf(savedOrder.getFeeCents(), 2) + " " + order.getFromCurrency()
                        + "\nTotal paid: " + BigDecimal.valueOf(savedOrder.getTotalCents(), 2) + " " + order.getFromCurrency();
            }
            if (pickup != null) instructions += "\nCash pickup at " + pickup
                    + ". Wait for pickup approval before traveling. Bring matching photo ID.";

            responseData.put("success", true);
            responseData.put("orderId", orderId);
            responseData.put("feeCents", savedOrder.getFeeCents());
            responseData.put("totalCents", savedOrder.getTotalCents());
            responseData.put("emailsSent", false);
            // Email delivery failures must not discard a paid order.
            var senderEmail = EmailUtility.createTransferConfirmationEmail(
                    confirmation.getSenderEmail(),
                    orderId,
                    confirmation.getSenderName(),
                    confirmation.getRecipientName(),
                    confirmation.getAmount(),
                    confirmation.getFromCurrency(),
                    confirmation.getConvertedAmount(),
                    confirmation.getToCurrency()
            );
            senderEmail.setText(senderEmail.getText() + instructions);
            boolean senderEmailSent = emailService.sendEmail(senderEmail).get(10, java.util.concurrent.TimeUnit.SECONDS);

            boolean recipientEmailSent = true;
            if (confirmation.getRecipientEmail() != null && !confirmation.getRecipientEmail().isBlank()) {
                var recipientEmail = EmailUtility.createTransferNotificationEmail(
                        confirmation.getRecipientEmail(),
                        orderId,
                        confirmation.getSenderName(),
                        confirmation.getConvertedAmount(),
                        confirmation.getToCurrency()
                );
                recipientEmail.setText(recipientEmail.getText() + instructions);
                recipientEmailSent = emailService.sendEmail(recipientEmail).get(10, java.util.concurrent.TimeUnit.SECONDS);
            }

                boolean adminEmailsSent = true;
                String[] configuredAdminEmails = adminSeedEmails == null ? new String[0] : adminSeedEmails.split(",");
                String[] adminRecipients = Arrays.stream(configuredAdminEmails)
                    .map(String::trim)
                    .filter(email -> !email.isBlank())
                    .distinct()
                    .toArray(String[]::new);
                if (adminRecipients.length > 0) {
                var adminEmail = EmailUtility.createAdminTransactionNotificationEmail(
                    adminRecipients,
                    orderId,
                    confirmation.getSenderName(),
                    confirmation.getRecipientName(),
                    confirmation.getAmount(),
                    confirmation.getFromCurrency(),
                    confirmation.getConvertedAmount(),
                    confirmation.getToCurrency()
                );
                adminEmail.setText(adminEmail.getText() + instructions);
                adminEmailsSent = emailService.sendEmail(adminEmail).get(10, java.util.concurrent.TimeUnit.SECONDS);
                }

            responseData.put("emailsSent", senderEmailSent && recipientEmailSent && adminEmailsSent);
            responseData.put("message", "Payment confirmed. Order is pending admin review.");
        } catch (Exception e) {
            responseData.putIfAbsent("success", false);
            responseData.put("message", responseData.containsKey("orderId")
                    ? "Payment confirmed. Notification delivery incomplete." : "Error processing payment.");
        }

        return responseData;
    }

    private String withSessionIdParam(String url) {
        if (url.contains("session_id={CHECKOUT_SESSION_ID}")) {
            return url;
        }
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + "session_id={CHECKOUT_SESSION_ID}";
    }

    private void init(String key) {
        Stripe.apiKey = key;
    }
}