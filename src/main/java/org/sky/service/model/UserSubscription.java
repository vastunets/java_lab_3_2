package org.sky.service.model;

import lombok.ToString;
import lombok.experimental.SuperBuilder;

@ToString(callSuper = true)
@SuperBuilder
public class UserSubscription extends SoftwareLicense {

    public UserSubscription(String productName, double basePrice, String tier) {
        super(productName, basePrice, tier);
    }

    public UserSubscription(String productName, double basePrice) {
        super(productName, basePrice);
    }

    @Override
    public double calculateBillingPrice() {
        double optionsTotal = getAppliedOptions().stream()
                .mapToDouble(CloudSync::getBasePrice)
                .sum();

        double total = getBasePrice() * resolveTierMultiplier() + optionsTotal;

        PromoCode promo = getAppliedPromo();
        if (promo != null && !promo.isExpired()) {
            total = total * (1.0 - promo.getDiscountPercent() / 100.0);
        }

        return Math.round(total * 100.0) / 100.0;
    }
}