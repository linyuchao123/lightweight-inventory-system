package com.example.inventory.user.dto;

import jakarta.validation.constraints.NotNull;

public class UpdateEnabledRequest {

    @NotNull
    private Boolean enabled;

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }
}
