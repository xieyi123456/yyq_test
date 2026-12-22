package com.webox.console;

import com.webox.common.ApiException;
import com.webox.console.ConsoleDtos.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Admin-only Console API. Access is enforced by the security chain (ROLE_ADMIN). */
@RestController
@RequestMapping("/api/console")
@RequiredArgsConstructor
public class ConsoleController {

    private final ConsoleService console;

    @Value("${app.uploads-dir}")
    private String uploadsDir;

    @GetMapping("/dishes")
    public DishPage dishes(@RequestParam(required = false) String q,
                           @RequestParam(required = false) String categories,
                           @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "20") int size) {
        return console.listDishes(q, categories, page, Math.min(size, 100));
    }

    @PostMapping("/dishes")
    public DishAdminView create(@Valid @RequestBody DishReq req) {
        return console.createDish(req);
    }

    @PutMapping("/dishes/{id}")
    public DishAdminView update(@PathVariable Long id, @Valid @RequestBody DishReq req) {
        return console.updateDish(id, req);
    }

    @PatchMapping("/dishes/{id}/active")
    public DishAdminView toggle(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) throw ApiException.badRequest("Field 'active' is required");
        return console.toggleActive(id, active);
    }

    @PostMapping("/upload")
    public Map<String, String> upload(@RequestParam("file") MultipartFile file) {
        return Map.of("url", console.upload(Path.of(uploadsDir).toAbsolutePath().normalize(), file));
    }

    @GetMapping("/menu/{date}")
    public List<MenuRowView> dayMenu(@PathVariable String date) {
        return console.dayMenu(LocalDate.parse(date));
    }

    @PutMapping("/menu/{date}")
    public List<MenuRowView> setDayMenu(@PathVariable String date, @Valid @RequestBody List<MenuRowReq> reqs) {
        return console.setDayMenu(LocalDate.parse(date), reqs);
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(defaultValue = "today") String date) {
        return console.dashboard("today".equals(date) ? LocalDate.now() : LocalDate.parse(date));
    }
}
