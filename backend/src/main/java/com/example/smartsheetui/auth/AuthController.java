
package com.example.smartsheetui.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.util.Map;
import java.util.UUID;

@Controller
public class AuthController {

    private final SmartsheetOAuthService oauth;
    private final TokenStore tokenStore;

    @Value("${ui.redirect-after:http://localhost:5173/?authed=true}")
    private String uiRedirectAfter;

    public AuthController(SmartsheetOAuthService oauth, TokenStore tokenStore) {
        this.oauth = oauth;
        this.tokenStore = tokenStore;
    }

    @GetMapping("/auth/login")
    public ResponseEntity<Void> login(HttpServletRequest request) {
        String state = UUID.randomUUID().toString();
        request.getSession(true).setAttribute("_oauth_state", state);
        String authorizeUrl = oauth.buildAuthorizeUrl(state);
        HttpHeaders headers = new HttpHeaders();
        headers.setLocation(URI.create(authorizeUrl));
        return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }

    @GetMapping("/auth/callback")
    public ResponseEntity<String> callback(HttpServletRequest request,
                                           @RequestParam("code") String code,
                                           @RequestParam("state") String state) {
        HttpSession session = request.getSession(false);
        if (session == null) return ResponseEntity.status(400).body("No session");
        Object expect = session.getAttribute("_oauth_state");
        if (expect == null || !expect.equals(state)) {
            return ResponseEntity.status(400).body("Invalid state");
        }
        try {
            Map<String, Object> token = oauth.exchangeCodeForToken(code);
            String sessionUserId = session.getId();
            tokenStore.save(sessionUserId, token);
            session.setAttribute("userId", sessionUserId);
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(uiRedirectAfter));
            return new ResponseEntity<>(headers, HttpStatus.FOUND);
        } catch (Exception e) {
            return ResponseEntity.status(502).body("Token exchange failed: " + e.getMessage());
        }
    }
}
