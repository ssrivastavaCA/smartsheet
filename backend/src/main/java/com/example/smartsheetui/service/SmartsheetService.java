package com.example.smartsheetui.service;

import com.example.smartsheetui.auth.TokenStore;
import com.smartsheet.api.Smartsheet;
import com.smartsheet.api.SmartsheetFactory;
import com.smartsheet.api.models.*;
import java.util.Collections;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class SmartsheetService {

    private final ObjectProvider<Smartsheet> patClientProvider;
    private final TokenStore tokenStore;

    // ✅ Cache clients per user — avoids re-allocating connection pools per request
    private final Map<String, Smartsheet> clientCache = new ConcurrentHashMap<>();

    public SmartsheetService(ObjectProvider<Smartsheet> patClientProvider,
                             TokenStore tokenStore) {
        this.patClientProvider = patClientProvider;
        this.tokenStore = tokenStore;
    }

    public Smartsheet clientForSession(HttpSession session) {
        if (session != null) {
            String userId = (String) session.getAttribute("userId");
            if (userId != null) {
                Map<String, Object> token = tokenStore.load(userId);
                if (token != null) {
                    Object at = token.get("access_token");
                    if (at != null) {
                        return clientCache.computeIfAbsent(userId,
                            id -> SmartsheetFactory.createDefaultClient(String.valueOf(at)));
                    }
                }
            }
        }
        Smartsheet pat = patClientProvider.getIfAvailable();
        if (pat != null) return pat;
        throw new IllegalStateException("No Smartsheet token available.");
    }

    public void evictClient(String userId) {
        clientCache.remove(userId);
    }

    public Map<String, Object> getSheetAsTable(long sheetId, HttpSession session)
            throws com.smartsheet.api.SmartsheetException {

        Smartsheet client = clientForSession(session);

        // ✅ Fetch without extras — no attachments, discussions, or cell history
        Sheet sheet = client.sheetResources().getSheet(
            sheetId,
            EnumSet.noneOf(SheetInclusion.class),
            null, null, null, null, null, null
        );

        Map<Long, String> colIdToTitle = sheet.getColumns().stream()
                .collect(Collectors.toMap(Column::getId, Column::getTitle));

        List<Map<String, Object>> columns = sheet.getColumns().stream()
                .map(c -> {
                    Map<String, Object> cm = new LinkedHashMap<>();
                    cm.put("id", c.getId());
                    cm.put("title", c.getTitle());
                    return cm;
                })
                .collect(Collectors.toList());

        List<Map<String, Object>> rows = new ArrayList<>(sheet.getRows().size());
        for (Row r : sheet.getRows()) {
            Map<String, Object> cellsByTitle = new LinkedHashMap<>();
            if (r.getCells() != null) {
                for (Cell cell : r.getCells()) {
                    String title = colIdToTitle.get(cell.getColumnId());
                    if (title == null) continue; // skip unknown columns
                    Object value = cell.getDisplayValue() != null
                            ? cell.getDisplayValue()
                            : cell.getValue();
                    cellsByTitle.put(title, value);
                }
            }
            Map<String, Object> rm = new LinkedHashMap<>();
            rm.put("rowId", r.getId());
            rm.put("cellsByTitle", cellsByTitle);
            rows.add(rm);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", sheet.getName());
        out.put("columns", columns);
        out.put("rows", rows);
        out.put("totalRowCount", rows.size());
        return out;
    }

    public Map<String, Object> updateApprovalCell(long sheetId,
                                              long rowId,
                                              List<String> approvalTitles,
                                              String newValue,
                                              HttpSession session)
        throws com.smartsheet.api.SmartsheetException {

    Smartsheet client = clientForSession(session);

    // ✅ Pass pageSize=1, page=1 with an empty rowIds set so the API returns
    //    column metadata but effectively zero row data
    Sheet sheet = client.sheetResources().getSheet(
        sheetId,
        null,                        // no extra inclusions
        null,                        // no exclusions
        Collections.emptySet(),      // rowIds = empty set → no rows returned
        null,                        // rowNumbers
        null,                        // columnIds
        1,                           // pageSize = 1
        1                            // page = 1
    );

    Long approvalColId = null;
    for (Column c : sheet.getColumns()) {
        for (String cand : approvalTitles) {
            if (norm(c.getTitle()).equals(norm(cand))) {
                approvalColId = c.getId();
                break;
            }
        }
        if (approvalColId != null) break;
    }

    if (approvalColId == null) {
        throw new IllegalStateException("Approval column not found: " + approvalTitles);
    }

    List<Cell> cells = new Cell.UpdateRowCellsBuilder()
            .addCell(approvalColId, newValue)
            .build();

    Row row = new Row();
    row.setId(rowId);
    row.setCells(cells);

    client.sheetResources().rowResources().updateRows(sheetId, List.of(row));

    Map<String, Object> resp = new LinkedHashMap<>();
    resp.put("ok", true);
    resp.put("rowId", rowId);
    resp.put("value", newValue);
    return resp;
}
    private static String norm(String s) {
        return (s == null ? "" : s).toLowerCase().replaceAll("[^a-z0-9]", "");
    }
}
