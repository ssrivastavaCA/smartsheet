
package com.example.smartsheetui.controller;

import com.example.smartsheetui.service.SmartsheetService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping
public class ApiController {

    private final SmartsheetService service;

    public ApiController(SmartsheetService service) {
        this.service = service;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of("ok", true);
    }

    /**
     * Fetch sheet rows with enforced rules:
     * 1) ChangeITOwner approval must be 'Submitted'
     * 2) Status must NOT be 'Cancelled'
     * 3) Optional ChangeITOwner filter via query param
     */
    @GetMapping("/api/sheet/{sheetId}")
    public ResponseEntity<?> getSheet(
            @PathVariable("sheetId") long sheetId,
            @RequestParam(name = "changeITOwner", required = false) String changeITOwner,
            @RequestParam(name = "approval", defaultValue = "Submitted") String approval,
            HttpSession session
    ) {
        try {
            Map<String, Object> data = service.getSheetAsTable(sheetId, session);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) data.getOrDefault("rows", List.of());

            final List<String> ownerTitles = List.of(
                    "ChangeITOwner", "Change IT Owner", "Change Owner", "Owner"
            );
            final List<String> approvalTitles = List.of(
                    "ChangeITOwner approval", "Change IT Owner Approval", "Approval"
            );
            final List<String> statusTitles = List.of(
                    "Status", "Change Status", "Request Status"
            );

            String wantedOwner = norm(changeITOwner);
            String wantedApproval = norm(approval);

            List<Map<String, Object>> filtered = new ArrayList<>();

            for (Map<String, Object> r : rows) {
                @SuppressWarnings("unchecked")
                Map<String, Object> cells = (Map<String, Object>) r.get("cellsByTitle");
                if (cells == null) continue;

                // A) Enforce ChangeITOwner approval = Submitted
                if (!wantedApproval.isEmpty()) {
                    Object av = getByAnyTitle(cells, approvalTitles);
                    if (av == null || !norm(String.valueOf(av)).equals(wantedApproval)) {
                        continue;
                    }
                }

                // B) Enforce Status != Cancelled
                Object sv = getByAnyTitle(cells, statusTitles);
                if (sv != null && norm(String.valueOf(sv)).equals("cancelled")) {
                    continue;
                }

                // C) Optional ChangeITOwner filter
                if (!wantedOwner.isEmpty()) {
                    Object ov = getByAnyTitle(cells, ownerTitles);
                    if (ov == null || !norm(String.valueOf(ov)).equals(wantedOwner)) {
                        continue;
                    }
                }

                filtered.add(r);
            }

            data.put("rows", filtered);
            data.put("totalRowCount", filtered.size());
            return ResponseEntity.ok(data);

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Server error",
                    "detail", e.getMessage()
            ));
        }
    }

    private static Object getByAnyTitle(Map<String, Object> cells, List<String> candidates) {
        for (String cand : candidates) {
            if (cells.containsKey(cand)) return cells.get(cand);
            for (String k : cells.keySet()) {
                if (norm(k).equals(norm(cand))) return cells.get(k);
            }
        }
        return null;
    }

    private static String norm(String s) {
        return (s == null ? "" : s).toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
