package org.sky.service.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.sky.service.exception.InvalidSubscriptionException;
import org.sky.service.exception.PromoCodeExpiredException;

@Getter
@ToString
@SuperBuilder
public abstract class SoftwareLicense {
    protected static final double BUSINESS_MULTIPLIER = 1.80;
    protected static final double ENTERPRISE_MULTIPLIER = 3.00;

    private final String productName;
    private double basePrice;

    @Builder.Default
    private String tier = "Individual";

    @Builder.Default
    private final List<CloudSync> appliedOptions = new ArrayList<>();

    private PromoCode appliedPromo;

    public SoftwareLicense(String productName, double basePrice, String tier) {
        if (productName == null || productName.isBlank()) {
            throw new InvalidSubscriptionException("Название подписки/владельца не может быть пустым.");
        }
        if (basePrice <= 0) {
            throw new InvalidSubscriptionException("Базовая стоимость подписки должна быть больше нуля: " + basePrice);
        }
        this.productName = productName;
        this.basePrice = basePrice;
        this.tier = (tier == null || tier.isBlank()) ? "Individual" : tier;
        this.appliedOptions = new ArrayList<>();
    }

    public SoftwareLicense(String productName, double basePrice) {
        this(productName, basePrice, "Individual");
    }

    public void addOption(CloudSync option) {
        if (option == null) {
            throw new IllegalArgumentException("Передаваемая опция CloudSync не может быть null.");
        }
        appliedOptions.add(option);
    }

    public void applyPromo(PromoCode promo) throws PromoCodeExpiredException {
        if (promo == null) {
            throw new IllegalArgumentException("Промокод не может быть null.");
        }
        if (promo.isExpired()) {
            throw new PromoCodeExpiredException(
                    "Срок действия промокода '" + promo.getCode() + "' истёк (" + promo.getExpirationDate() + ")."
            );
        }
        this.appliedPromo = promo;
    }

    public List<CloudSync> getAppliedOptions() {
        return Collections.unmodifiableList(appliedOptions);
    }

    protected double resolveTierMultiplier() {
        if (tier == null) {
            return 1.0;
        }
        return switch (tier) {
            case "Individual" -> 1.0;
            case "Business" -> BUSINESS_MULTIPLIER;
            case "Enterprise" -> ENTERPRISE_MULTIPLIER;
            default -> 1.0;
        };
    }

    public abstract double calculateBillingPrice();
}