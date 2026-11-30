package com.example.inventory.catalog.dto;

import jakarta.validation.constraints.NotBlank;

public class UpdatePartyRequest {

    @NotBlank
    private String name;

    private String contact;

    private String phone;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }
}
