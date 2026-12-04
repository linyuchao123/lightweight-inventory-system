package com.example.inventory.user.dto;

/** 个人资料入参：只含可编辑字段，不含 username / role / enabled。 */
public class UpdateProfileRequest {

    private String realName = "";
    private String phone = "";
    private String email = "";
    private String note = "";

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
