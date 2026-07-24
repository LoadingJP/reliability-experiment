package com.jhabindra.research.experimentrunner.config;

import java.math.BigDecimal;

public class PayloadSettings {

    private String accountId = "acct-research-001";
    private String merchantId = "merchant-research-001";
    private BigDecimal amount = BigDecimal.valueOf(42.00);
    private BigDecimal changedAmount = BigDecimal.valueOf(43.00);
    private String currency = "USD";

    public String getAccountId() {
        return accountId;
    }

    public void setAccountId(String accountId) {
        this.accountId = accountId;
    }

    public String getMerchantId() {
        return merchantId;
    }

    public void setMerchantId(String merchantId) {
        this.merchantId = merchantId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getChangedAmount() {
        return changedAmount;
    }

    public void setChangedAmount(BigDecimal changedAmount) {
        this.changedAmount = changedAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }
}
