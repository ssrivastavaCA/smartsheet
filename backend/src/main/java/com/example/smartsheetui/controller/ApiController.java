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

    // ✅ Static constants — declared at class level, not inside the method
    private static final List<String> OWNER_TITLES = List.of(
            "ChangeITOwner", "Change IT Owner", "Change Owner", "Owner"
    );
    private static final List<String> APPROVAL_TITLES = List.of(
            "ChangeITOwner approval", "Change IT Owner Approval", "Approval"
    );
    private static final List<String> STATUS_TITLES = List.of(
            "Status", "Change Status", "Request Status"
    );

    public ApiController(SmartsheetService service) {
        this.service = service;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of("ok", true);
    }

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

            String wantedOwner    = norm(changeITOwner);
            String wantedApproval = norm(approval);

            // ✅ Build normalized key cache once from the first row's keys
            Map<String, String> normKeyCache = new HashMap<>();
            if (!rows.isEmpty()) {
                @SuppressWarnings("unchecked")
                Map<String, Object> firstCells = (Map<String, Object>) rows.get(0).get("cellsByTitle");
                if (firstCells != null) {
                    firstCells.keySet().forEach(k -> normKeyCache.put(norm(k), k));
                }
            }

            List<Map<String, Object>> filtered = new ArrayList<>();

            for (Map<String, Object> r : rows) {
                @SuppressWarnings("unchecked")
                Map<String, Object> cells = (Map<String, Object>) r.get("cellsByTitle");
                if (cells == null) continue;

                // A) Enforce approval = Submitted
                if (!wantedApproval.isEmpty()) {
                    Object av = getByAnyTitle(cells, APPROVAL_TITLES, normKeyCache);
                    if (av == null || !norm(String.valueOf(av)).equals(wantedApproval)) continue;
                }

                // B) Enforce Status != Cancelled
                Object sv = getByAnyTitle(cells, STATUS_TITLES, normKeyCache);
                if (sv != null && norm(String.valueOf(sv)).equals("cancelled")) continue;

                // C) Optional owner filter
                if (!wantedOwner.isEmpty()) {
                    Object ov = getByAnyTitle(cells, OWNER_TITLES, normKeyCache);
                    if (ov == null || !norm(String.valueOf(ov)).equals(wantedOwner)) continue;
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

    private static Object getByAnyTitle(Map<String, Object> cells,
                                         List<String> candidates,
                                         Map<String, String> normKeyCache) {
        for (String cand : candidates) {
            // Exact match first (fastest)
            if (cells.containsKey(cand)) return cells.get(cand);
            // Normalized match via cache
            String originalKey = normKeyCache.get(norm(cand));
            if (originalKey != null) return cells.get(originalKey);
        }
        return null;
    }

    private static String norm(String s) {
        return (s == null ? "" : s).toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
