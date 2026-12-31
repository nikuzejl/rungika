package com.rungika;

import com.rungika.controller.CheckoutDetails;
import com.rungika.controller.CheckoutPayment;
import com.rungika.controller.StripeController;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TransferFeeTest {
    @ParameterizedTest
    @CsvSource({"10,1050", "10.09,1059", "10.10,1061", "100,10500", "10000,1050000"})
    void checkoutAddsRoundedFeeToPrincipal(String amount, long totalCents) throws Exception {
        var controller = new StripeController() {
            @Override
            public Map<String, String> handleRequest(CheckoutPayment payment, Map<String, String> metadata) {
                assertEquals(totalCents, payment.getAmount());
                assertEquals("CAD", payment.getCurrency());
                assertEquals("Bank of Kigali", metadata.get("recipientBankName"));
                return Map.of();
            }
        };
        ReflectionTestUtils.setField(controller, "successUrl", "https://example.org/success");
        var details = new CheckoutDetails();
        details.setTransferDetails(new HashMap<>(Map.of("amount", amount, "fromCurrency", "CAD",
                "destinationCountry", "Rwanda", "toCurrency", "USD", "receiveMethod", "Bank Transfer",
                "recipientBankName", "Bank of Kigali")));
        controller.submitPaymentDetails(details);
    }
}
