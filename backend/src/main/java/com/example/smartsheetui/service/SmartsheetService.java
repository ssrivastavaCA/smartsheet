
package com.example.smartsheetui.service;

import com.example.smartsheetui.auth.TokenStore;
import com.smartsheet.api.Smartsheet;
import com.smartsheet.api.SmartsheetFactory;
import com.smartsheet.api.models.Cell;
import com.smartsheet.api.models.Column;
import com.smartsheet.api.models.Row;
import com.smartsheet.api.models.Sheet;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class SmartsheetService {

    private final ObjectProvider<Smartsheet> patClientProvider; // optional global PAT client
    private final TokenStore tokenStore;

    public SmartsheetService(ObjectProvider<Smartsheet> patClientProvider,
                             TokenStore tokenStore) {
        this.patClientProvider = patClientProvider;
        this.tokenStore = tokenStore;
    }

    /** Build a client for the current session user (OAuth), or fallback to PAT if present. */
    public Smartsheet clientForSession(HttpSession session) {
        if (session != null) {
            String userId = (String) session.getAttribute("userId");
            if (userId != null) {
                Map<String, Object> token = tokenStore.load(userId);
                if (token != null) {
                    Object at = token.get("access_token");
                    if (at != null) {
                        return SmartsheetFactory.createDefaultClient(String.valueOf(at));
                    }
                }
            }
        }
        Smartsheet pat = patClientProvider.getIfAvailable();
        if (pat != null) return pat;
        throw new IllegalStateException("No Smartsheet token available: user not authenticated and no PAT configured.");
    }

    /** Normalized table for UI rendering */
    public Map<String, Object> getSheetAsTable(long sheetId, HttpSession session) throws com.smartsheet.api.SmartsheetException {
        Smartsheet client = clientForSession(session);
        Sheet sheet = client.sheetResources().getSheet(sheetId);

        List<Map<String, Object>> columns = new ArrayList<>();
        for (Column c : sheet.getColumns()) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("id", c.getId());
            cm.put("title", c.getTitle());
            columns.add(cm);
        }

        Map<Long, String> colIdToTitle = sheet.getColumns().stream()
                .collect(Collectors.toMap(Column::getId, Column::getTitle));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Row r : sheet.getRows()) {
            Map<String, Object> cellsByTitle = new LinkedHashMap<>();
            if (r.getCells() != null) {
                for (Cell cell : r.getCells()) {
                    String title = colIdToTitle.get(cell.getColumnId());
                    Object value = (cell.getDisplayValue() != null) ? cell.getDisplayValue() : cell.getValue();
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

    /** Update approval cell */
    public Map<String, Object> updateApprovalCell(long sheetId,
                                                  long rowId,
                                                  List<String> approvalTitles,
                                                  String newValue,
                                                  HttpSession session) throws com.smartsheet.api.SmartsheetException {
        Smartsheet client = clientForSession(session);
        Sheet sheet = client.sheetResources().getSheet(sheetId);

        Long approvalColId = null;
        for (Column c : sheet.getColumns()) {
            String ct = c.getTitle();
            for (String cand : approvalTitles) {
                if (norm(ct).equals(norm(cand))) { approvalColId = c.getId(); break; }
            }
            if (approvalColId != null) break;
        }
        if (approvalColId == null) throw new IllegalStateException("Approval column not found: " + approvalTitles);

        List<Cell> cells = new Cell.UpdateRowCellsBuilder().addCell(approvalColId, newValue).build();
        Row row = new Row();
        row.setId(rowId);
        row.setCells(cells);
        client.sheetResources().rowResources().updateRows(sheetId, List.of(row));

        Map<String,Object> resp = new LinkedHashMap<>();
        resp.put("ok", true);
        resp.put("rowId", rowId);
        resp.put("value", newValue);
        return resp;
    }

    private static String norm(String s) { return (s==null?"":s).toLowerCase().replaceAll("[^a-z0-9]", ""); }
}
