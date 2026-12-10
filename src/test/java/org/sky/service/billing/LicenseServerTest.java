package org.sky.service.billing;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sky.service.exception.DuplicateSubscriptionException;
import org.sky.service.exception.InsufficientFundsException;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;
import org.sky.service.exception.SubscriptionNotFoundException;
import org.sky.service.model.CloudSync;
import org.sky.service.model.CorporateSubscription;
import org.sky.service.model.PromoCode;
import org.sky.service.model.SoftwareLicense;
import org.sky.service.model.UserSubscription;
import org.sky.service.service.impl.EmailNotification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LicenseServerTest {

    private LicenseServer server;

    @BeforeEach
    void setUp() {
        server = new LicenseServer(new EmailNotification());
    }

    // 1. Расчёт стоимости подписки с учётом тарифа, нескольких опций и промокода
    @Test
    void calculateBillingPrice_withTierOptionsAndPromo_returnsExpectedTotal() throws PromoCodeExpiredException {
        // Arrange
        UserSubscription sub = new UserSubscription("CodePulse IDE", 500.0, "Business"); // 500 * 1.8 = 900
        sub.addOption(new CloudSync("Git Sync", 100.0));                                 // +100 -> 1000
        sub.addOption(new CloudSync("Auto Backup", 200.0));                              // +200 -> 1200
        PromoCode promo = PromoCode.builder()
                .code("SAVE10")
                .discountPercent(10)                                                     // -10% -> 1080
                .expirationDate(LocalDate.now().plusDays(30))
                .build();
        sub.applyPromo(promo);

        // Act
        double actualPrice = sub.calculateBillingPrice();

        // Assert
        assertEquals(1080.0, actualPrice, 0.01);
    }

    // 2. Выброс InvalidSubscriptionException при отрицательной стоимости
    @Test
    void createSubscription_withNegativePrice_throwsInvalidSubscriptionException() {
        // Arrange
        double invalidPrice = -100.0;

        // Act & Assert
        assertThrows(InvalidSubscriptionException.class,
                () -> new UserSubscription("BrokenApp", invalidPrice, "Individual"));
    }

    // 3. Выброс SubscriptionNotFoundException при оплате несуществующего email
    @Test
    void processPaymentByEmail_unknownEmail_throwsSubscriptionNotFoundException() {
        // Arrange
        String unknownEmail = "missing@example.com";

        // Act & Assert
        assertThrows(SubscriptionNotFoundException.class,
                () -> server.processPaymentByEmail(unknownEmail));
    }

    // 4. Фильтрация Stream API: findVipClients возвращает только подписки дороже порога
    @Test
    void findVipClients_filtersOnlyAboveThreshold() throws DuplicateSubscriptionException {
        // Arrange
        UserSubscription cheap = new UserSubscription("Basic", 300.0, "Individual");            // 300
        UserSubscription medium = new UserSubscription("Mid", 1000.0, "Business");              // 1800
        CorporateSubscription vip = new CorporateSubscription("Corp", 1000.0, "Enterprise", 2); // 6000

        server.registerSubscription("cheap@test.com", cheap, 5000.0);
        server.registerSubscription("mid@test.com", medium, 5000.0);
        server.registerSubscription("vip@test.com", vip, 10000.0);

        // Act
        List<SoftwareLicense> vipClients = server.findVipClients(1500.0);

        // Assert
        assertEquals(2, vipClients.size());
        assertTrue(vipClients.stream().allMatch(s -> s.calculateBillingPrice() > 1500.0));
    }

    // 5. Агрегация Stream API: calculateTotalRevenue суммирует цены всех подписок в базе
    @Test
    void calculateTotalRevenue_sumsAllSubscriptionsInDatabase() throws DuplicateSubscriptionException {
        // Arrange
        UserSubscription s1 = new UserSubscription("App1", 500.0, "Individual");             // 500
        UserSubscription s2 = new UserSubscription("App2", 1000.0, "Business");              // 1800
        CorporateSubscription s3 = new CorporateSubscription("App3", 200.0, "Individual", 3); // 600

        server.registerSubscription("a@test.com", s1, 5000.0);
        server.registerSubscription("b@test.com", s2, 5000.0);
        server.registerSubscription("c@test.com", s3, 5000.0);

        // Act
        double totalRevenue = server.calculateTotalRevenue();

        // Assert
        assertEquals(2900.0, totalRevenue, 0.01);
    }

    // 6. Собственный тест #1: просроченный промокод выбрасывает PromoCodeExpiredException
    @Test
    void applyPromo_expiredPromoCode_throwsPromoCodeExpiredException() {
        // Arrange
        UserSubscription sub = new UserSubscription("Editor", 400.0, "Individual");
        PromoCode expired = PromoCode.builder()
                .code("OLD2020")
                .discountPercent(25)
                .expirationDate(LocalDate.now().minusDays(1))
                .build();

        // Act & Assert
        assertThrows(PromoCodeExpiredException.class, () -> sub.applyPromo(expired));
    }

    // 7. Собственный тест #2: группировка и подсчёт по тарифам + нехватка средств при оплате
    @Test
    void groupByTierAndCountByTier_returnsAccurateCounts() throws DuplicateSubscriptionException {
        // Arrange
        server.registerSubscription("u1@test.com", new UserSubscription("A", 500.0, "Enterprise"), 5000.0);
        server.registerSubscription("u2@test.com", new UserSubscription("B", 700.0, "Enterprise"), 5000.0);
        server.registerSubscription("u3@test.com", new UserSubscription("C", 300.0, "Business"), 5000.0);

        // Act
        long enterpriseCount = server.countByTier("Enterprise");
        Map<String, List<SoftwareLicense>> grouped = server.groupByTier();

        // Assert
        assertEquals(2, enterpriseCount);
        assertEquals(2, grouped.get("Enterprise").size());
        assertEquals(1, grouped.get("Business").size());
    }

    // 8. Дополнительный тест: нехватка средств выбрасывает InsufficientFundsException
    @Test
    void processPaymentByEmail_insufficientBalance_throwsInsufficientFundsException()
            throws DuplicateSubscriptionException {
        // Arrange
        UserSubscription expensive = new UserSubscription("ProTool", 2000.0, "Enterprise"); // 6000
        server.registerSubscription("poor@test.com", expensive, 100.0);

        // Act & Assert
        assertThrows(InsufficientFundsException.class,
                () -> server.processPaymentByEmail("poor@test.com"));
    }
}
