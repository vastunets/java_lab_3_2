package org.sky.service.model;


import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;
import org.sky.service.exception.InvalidPromoCodeException;

@Getter
@ToString
@Builder
public class PromoCode {
    private final String code;
    private final int discountPercent;
    private final LocalDate expirationDate;

    public PromoCode(String code, int discountPercent, LocalDate expirationDate)
    {
        if (code == null || code.isBlank() || !code.matches("^[A-Za-z0-9_-]{3,20}$")) {
            throw new InvalidPromoCodeException("Некорректный промокод " + code);
        }
        if (discountPercent < 0 || discountPercent > 100) {
            throw new InvalidPromoCodeException("Скидка должна быть в диапазоне от 0 до 100 %. Размер скидки: " + discountPercent);
        }
        this.code = code;
        this.discountPercent = discountPercent;
        this.expirationDate = expirationDate;
    }

    public boolean isExpired() {
        return expirationDate != null && expirationDate.isBefore(LocalDate.now());
    }
}
