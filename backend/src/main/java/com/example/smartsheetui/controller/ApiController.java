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

        // Build normalized key cache once from first row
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

            // A) Approval filter
            if (!wantedApproval.isEmpty()) {
                Object av = getByAnyTitle(cells, approvalTitles, normKeyCache);
                if (av == null || !norm(String.valueOf(av)).equals(wantedApproval)) continue;
            }

            // B) Skip cancelled
            Object sv = getByAnyTitle(cells, statusTitles, normKeyCache);
            if (sv != null && norm(String.valueOf(sv)).equals("cancelled")) continue;

            // C) Owner filter
            if (!wantedOwner.isEmpty()) {
                Object ov = getByAnyTitle(cells, ownerTitles, normKeyCache);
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

private static final List<String> ownerTitles    = List.of("ChangeITOwner", "Change IT Owner", "Change Owner", "Owner");
private static final List<String> approvalTitles = List.of("ChangeITOwner approval", "Change IT Owner Approval", "Approval");
private static final List<String> statusTitles   = List.of("Status", "Change Status", "Request Status");

private static Object getByAnyTitle(Map<String, Object> cells,
                                     List<String> candidates,
                                     Map<String, String> normKeyCache) {
    for (String cand : candidates) {
        if (cells.containsKey(cand)) return cells.get(cand);
        String original = normKeyCache.get(norm(cand));
        if (original != null) return cells.get(original);
    }
    return null;
}

private static String norm(String s) {
    return (s == null ? "" : s).toLowerCase().replaceAll("[^a-z0-9]", "");
}
