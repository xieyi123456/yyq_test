package com.webox.auth;

import com.webox.auth.AuthDtos.AuthRes;
import com.webox.auth.AuthDtos.LoginReq;
import com.webox.auth.AuthDtos.RegisterReq;
import com.webox.auth.AuthDtos.UserView;
import com.webox.common.ApiException;
import com.webox.common.JwtUtil;
import com.webox.user.Preference;
import com.webox.user.PreferenceRepository;
import com.webox.user.User;
import com.webox.user.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final Pattern EMAIL = Pattern.compile("^[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern LETTERS_AND_DIGITS = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,100}$");

    private final UserRepository users;
    private final PreferenceRepository preferences;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;

    /** Current user id is injected as principal by JwtAuthFilter. */
    public static Long currentUserId() {
        return (Long) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public static UserView toView(User u) {
        return new UserView(u.getId(), u.getEmail(), u.getRole(), u.getDisplayName());
    }

    @PostMapping("/register")
    public AuthRes register(@Valid @RequestBody RegisterReq req) {
        String email = req.email() == null ? "" : req.email().trim().toLowerCase();
        if (!EMAIL.matcher(email).matches()) throw ApiException.badRequest("Please enter a valid email address");
        if (req.password() == null || !LETTERS_AND_DIGITS.matcher(req.password()).matches())
            throw ApiException.badRequest("Password must be at least 8 characters and contain both letters and numbers");
        if (users.existsByEmailIgnoreCase(email))
            throw ApiException.conflict("This email is already registered. Please sign in instead.", java.util.Map.of());
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(User.ROLE_USER);
        u.setDisplayName(req.displayName() == null || req.displayName().isBlank() ? email.split("@")[0] : req.displayName().trim());
        users.save(u);
        Preference p = new Preference();
        p.setUserId(u.getId());
        preferences.save(p);
        return new AuthRes(jwt.issue(u.getId(), u.getEmail(), u.getRole()), toView(u));
    }

    @PostMapping("/login")
    public AuthRes login(@Valid @RequestBody LoginReq req) {
        User u = users.findByEmailIgnoreCase(req.email().trim()).orElse(null);
        // Generic message: do not reveal whether the email exists
        if (u == null || !encoder.matches(req.password(), u.getPasswordHash()))
            throw ApiException.unauthorized("Incorrect email or password");
        return new AuthRes(jwt.issue(u.getId(), u.getEmail(), u.getRole()), toView(u));
    }

    @GetMapping("/me")
    public UserView me() {
        return toView(users.findById(currentUserId()).orElseThrow(() -> ApiException.notFound("User not found")));
    }
}
