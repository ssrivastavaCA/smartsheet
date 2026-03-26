
package com.example.smartsheetui.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Map;

@Service
public class SmartsheetOAuthService {

    @Value("${smartsheet.client-id}")
    private String clientId;

    @Value("${smartsheet.client-secret}")
    private String clientSecret;

    @Value("${smartsheet.redirect-uri}")
    private String redirectUri;

    @Value("${smartsheet.base-auth:https://app.smartsheet.com}")
    private String baseAuth; // authorize host (UI)

    @Value("${smartsheet.base-api:https://api.smartsheet.com}")
    private String baseApi;  // token/API host (US/EU/AU)

    @Value("${smartsheet.scopes:READ_SHEETS WRITE_SHEETS}")
    private String scopes;   // space-delimited per Smartsheet OAuth

    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * Build the Smartsheet authorize URL.
     * Important: call encode() so spaces in scope are encoded as %20 and redirect_uri is encoded.
     */
    public String buildAuthorizeUrl(String state) {
        return UriComponentsBuilder.fromHttpUrl(baseAuth + "/b/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", clientId)
                .queryParam("scope", scopes)
                .queryParam("state", state)
                .queryParam("redirect_uri", redirectUri)
                .build()       // do NOT pass true; we want Spring to encode
                .encode()      // URL-encode spaces and reserved chars
                .toUriString();
    }

    /**
     * Exchange authorization code for access/refresh tokens using x-www-form-urlencoded as per OAuth spec.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> exchangeCodeForToken(String code) {
        String tokenUrl = baseApi + "/2.0/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("code", code);
        form.add("redirect_uri", redirectUri); // must exactly match authorize step & app registration

        HttpEntity<MultiValueMap<String, String>> req = new HttpEntity<>(form, headers);
        ResponseEntity<Map> resp = restTemplate.exchange(tokenUrl, HttpMethod.POST, req, Map.class);
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new RuntimeException("Bad token response: " + resp.getStatusCode());
        }
        return resp.getBody();
    }

    /**
     * Refresh an access token using x-www-form-urlencoded.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> refresh(Map<String, Object> token) {
        Object rt = token.get("refresh_token");
        if (rt == null) throw new RuntimeException("No refresh_token present");

        String tokenUrl = baseApi + "/2.0/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("refresh_token", String.valueOf(rt));

        HttpEntity<MultiValueMap<String, String>> req = new HttpEntity<>(form, headers);
        ResponseEntity<Map> resp = restTemplate.exchange(tokenUrl, HttpMethod.POST, req, Map.class);
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new RuntimeException("Bad refresh response: " + resp.getStatusCode());
        }
        return resp.getBody();
    }
}
