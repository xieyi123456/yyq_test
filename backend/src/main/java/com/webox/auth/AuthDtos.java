package com.webox.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterReq(
            @NotBlank @Size(max = 200, message = "Email must be at most 200 characters") String email,
            @NotBlank @Size(max = 100, message = "Password must be at most 100 characters") String password,
            @Size(max = 50, message = "Name must be at most 50 characters") String displayName) {}

    public record LoginReq(
            @NotBlank @Size(max = 200) String email,
            @NotBlank @Size(max = 100) String password) {}

    public record UserView(Long id, String email, String role, String displayName) {}

    public record AuthRes(String token, UserView user) {}
}
