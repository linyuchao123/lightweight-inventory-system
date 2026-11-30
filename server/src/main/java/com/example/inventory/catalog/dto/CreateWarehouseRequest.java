package com.example.inventory.catalog.dto;

import jakarta.validation.constraints.NotBlank;

public class CreateWarehouseRequest {

    @NotBlank
    private String code;

    @NotBlank
    private String name;

    private String location;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }
}
