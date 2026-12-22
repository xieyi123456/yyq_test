package com.webox.ai;

import com.webox.auth.AuthController;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.PrintWriter;

/**
 * Streaming AI assistant endpoint. SSE events: delta / done / error.
 * Written synchronously to the servlet response so the chunked stream is
 * terminated cleanly (async SseEmitter closes can cut the framing short).
 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    public record AskReq(@NotBlank @Size(max = 200) String query) {}

    private final AiService aiService;

    @PostMapping(value = "/recommend", produces = "text/event-stream;charset=UTF-8")
    public void recommend(@Valid @RequestBody AskReq req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/event-stream;charset=UTF-8");
        resp.setHeader("Cache-Control", "no-cache");
        resp.setHeader("X-Accel-Buffering", "no");
        PrintWriter out = resp.getWriter();
        aiService.streamRecommendation(AuthController.currentUserId(), req.query().trim(), out);
        out.flush();
    }
}
