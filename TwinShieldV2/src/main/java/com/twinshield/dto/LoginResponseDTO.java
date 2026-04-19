package com.twinshield.dto;

public class LoginResponseDTO {
    private Long userId;
    private String name;
    private String email;
    private String phone;
    private String role;
    private boolean success;
    private String message;

    public LoginResponseDTO() {}
    public LoginResponseDTO(boolean success, String message) {
        this.success = success; this.message = message;
    }

    public Long getUserId()                     { return userId; }
    public void setUserId(Long userId)          { this.userId = userId; }
    public String getName()                     { return name; }
    public void setName(String name)            { this.name = name; }
    public String getEmail()                    { return email; }
    public void setEmail(String email)          { this.email = email; }
    public String getPhone()                    { return phone; }
    public void setPhone(String phone)          { this.phone = phone; }
    public String getRole()                     { return role; }
    public void setRole(String role)            { this.role = role; }
    public boolean isSuccess()                  { return success; }
    public void setSuccess(boolean success)     { this.success = success; }
    public String getMessage()                  { return message; }
    public void setMessage(String message)      { this.message = message; }
}
