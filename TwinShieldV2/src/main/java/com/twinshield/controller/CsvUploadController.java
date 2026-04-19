package com.twinshield.controller;

import com.twinshield.dto.TransactionRequestDTO;
import com.twinshield.dto.TransactionResponseDTO;
import com.twinshield.service.TransactionService;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;

/**
 * CsvUploadController — reads real HDFC bank statement files.
 *
 * HDFC CSV/XLS Format:
 *   Col 0: Date        (03/03/26)
 *   Col 1: Narration   (UPI-MERCHANT-...)
 *   Col 2: Chq/Ref No
 *   Col 3: Value Date
 *   Col 4: Withdrawal  (debit — empty if credit)
 *   Col 5: Deposit     (credit — empty if debit)
 *   Col 6: Balance
 *
 * Supports: .csv, .xls, .xlsx
 */
@RestController
@RequestMapping("/api/upload")
@CrossOrigin(origins = "*")
public class CsvUploadController {

    private static final Logger logger = LoggerFactory.getLogger(CsvUploadController.class);

    @Autowired
    private TransactionService transactionService;

    // ─── Upload endpoint ──────────────────────────────────────────

    @PostMapping("/csv")
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam("file")   MultipartFile file,
            @RequestParam("userId") Long userId,
            @RequestParam(value = "userIp", defaultValue = "103.255.144.74") String userIp) {

        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        logger.info("[TwinShield][Upload] file={} userId={} ip={}", filename, userId, userIp);

        List<Map<String, Object>> parsedRows;

        try {
            if (filename.endsWith(".xls")) {
                parsedRows = parseXls(file, false);
            } else if (filename.endsWith(".xlsx")) {
                parsedRows = parseXls(file, true);
            } else {
                parsedRows = parseCsv(file);
            }
        } catch (Exception e) {
            logger.error("[TwinShield][Upload] Parse failed: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", "Could not read file: " + e.getMessage()));
        }

        logger.info("[TwinShield][Upload] Parsed {} transaction rows", parsedRows.size());

        // Run anomaly engine on each row
        List<Map<String, Object>> results = new ArrayList<>();
        for (Map<String, Object> row : parsedRows) {
            try {
                double amount = (double) row.get("amount");
                String type   = (String) row.get("type");
                String device = (String) row.get("device");
                String narration = (String) row.get("narration");
                String date   = (String) row.get("date");

                TransactionRequestDTO req = new TransactionRequestDTO();
                req.setUserId(userId);
                req.setAmount(amount);
                req.setDevice(device);
                req.setLocation(userIp); // use real user IP

                TransactionResponseDTO result = transactionService.processTransaction(req);

                Map<String, Object> r = new LinkedHashMap<>();
                r.put("id",            result.getId());
                r.put("date",          date);
                r.put("narration",     narration);
                r.put("amount",        amount);
                r.put("type",          type);
                r.put("device",        device);
                r.put("location",      userIp);
                r.put("anomaly",       result.getAnomaly());
                r.put("riskLevel",     result.getRiskLevel().name());
                r.put("anomalyReasons",result.getAnomalyReasons());
                results.add(r);

            } catch (Exception e) {
                logger.warn("[TwinShield][Upload] Row skipped: {}", e.getMessage());
            }
        }

        // Summary
        long high   = results.stream().filter(r -> "HIGH".equals(r.get("riskLevel"))).count();
        long medium = results.stream().filter(r -> "MEDIUM".equals(r.get("riskLevel"))).count();
        long low    = results.stream().filter(r -> "LOW".equals(r.get("riskLevel"))).count();
        long anomalies = results.stream().filter(r -> Boolean.TRUE.equals(r.get("anomaly"))).count();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("totalProcessed",   results.size());
        response.put("anomaliesDetected",anomalies);
        response.put("highRisk",   high);
        response.put("mediumRisk", medium);
        response.put("lowRisk",    low);
        response.put("transactions", results);

        logger.info("[TwinShield][Upload] Done: {} processed | {} HIGH | {} MEDIUM | {} anomalies",
                results.size(), high, medium, anomalies);

        return ResponseEntity.ok(response);
    }

    // ─── XLS/XLSX Parser ─────────────────────────────────────────

    private List<Map<String, Object>> parseXls(MultipartFile file, boolean isXlsx) throws Exception {
        Workbook wb = isXlsx
                ? new XSSFWorkbook(file.getInputStream())
                : new HSSFWorkbook(file.getInputStream());

        Sheet sheet = wb.getSheetAt(0);
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean headerFound = false;

        for (Row row : sheet) {
            if (row == null) continue;
            String col0 = getCellStr(row.getCell(0));

            // Find header row
            if (!headerFound) {
                if ("Date".equals(col0)) { headerFound = true; }
                continue;
            }

            // Skip separator and summary rows
            if (col0.startsWith("*") || col0.startsWith("STATEMENT")
                    || col0.startsWith("Opening") || col0.startsWith("Generated")
                    || col0.startsWith("---") || col0.isBlank()) continue;

            String withdrawal = getCellStr(row.getCell(4));
            String deposit    = getCellStr(row.getCell(5));

            // Parse withdrawal (DEBIT)
            if (!withdrawal.isBlank()) {
                try {
                    double amt = Double.parseDouble(withdrawal.replace(",", ""));
                    if (amt > 0) {
                        rows.add(buildRow(col0,
                                getCellStr(row.getCell(1)), amt, "DEBIT"));
                    }
                } catch (NumberFormatException ignored) {}
            }

            // Parse deposit (CREDIT) — also check for large unusual credits
            if (!deposit.isBlank()) {
                try {
                    double amt = Double.parseDouble(deposit.replace(",", ""));
                    if (amt > 0) {
                        rows.add(buildRow(col0,
                                getCellStr(row.getCell(1)), amt, "CREDIT"));
                    }
                } catch (NumberFormatException ignored) {}
            }
        }
        wb.close();
        return rows;
    }

    // ─── CSV Parser (HDFC format) ─────────────────────────────────

    private List<Map<String, Object>> parseCsv(MultipartFile file) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        boolean headerFound = false;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;

                String[] cols = splitCsvLine(line);
                if (cols.length == 0) continue;
                String col0 = cols[0].trim().replace("\"", "");

                // Find header row
                if (!headerFound) {
                    if ("Date".equals(col0)) { headerFound = true; }
                    continue;
                }

                // Skip separator/summary rows
                if (col0.startsWith("*") || col0.startsWith("STATEMENT")
                        || col0.startsWith("Opening") || col0.startsWith("Generated")
                        || col0.startsWith("---") || col0.isBlank()) continue;

                if (cols.length < 6) continue;

                String narration  = cols.length > 1 ? cols[1].trim().replace("\"", "") : "";
                String withdrawal = cols.length > 4 ? cols[4].trim().replace("\"", "") : "";
                String deposit    = cols.length > 5 ? cols[5].trim().replace("\"", "") : "";

                if (!withdrawal.isBlank()) {
                    try {
                        double amt = Double.parseDouble(withdrawal.replace(",", ""));
                        if (amt > 0) rows.add(buildRow(col0, narration, amt, "DEBIT"));
                    } catch (NumberFormatException ignored) {}
                }

                if (!deposit.isBlank()) {
                    try {
                        double amt = Double.parseDouble(deposit.replace(",", ""));
                        if (amt > 0) rows.add(buildRow(col0, narration, amt, "CREDIT"));
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return rows;
    }

    // ─── Build row from parsed data ───────────────────────────────

    private Map<String, Object> buildRow(String date, String narration,
                                          double amount, String type) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("date",      date);
        row.put("narration", extractMerchant(narration));
        row.put("amount",    amount);
        row.put("type",      type);
        row.put("device",    detectDevice(narration));
        return row;
    }

    // ─── Extract merchant name from UPI narration ─────────────────

    private String extractMerchant(String narration) {
        if (narration == null || narration.isBlank()) return "Unknown";

        // Format: UPI-MERCHANT-PHONE@UPI-REF-DESCRIPTION
        // Take the last part after final dash for description
        if (narration.contains("-")) {
            String[] parts = narration.split("-");
            // Description is usually the last segment
            String last = parts[parts.length - 1].trim();
            if (!last.isBlank() && !last.matches("[0-9@]+")) {
                return last;
            }
            // Fallback: second segment is merchant name
            if (parts.length > 1) {
                String merchant = parts[1].trim();
                if (!merchant.isBlank()) return merchant;
            }
        }
        return narration.length() > 40 ? narration.substring(0, 40) : narration;
    }

    // ─── Detect device type from narration ───────────────────────

    private String detectDevice(String narration) {
        if (narration == null) return "trusted";
        String u = narration.toUpperCase();
        if (u.contains("UPI"))      return "mobile-upi";
        if (u.contains("ATM"))      return "atm-card";
        if (u.contains("NEFT"))     return "net-banking";
        if (u.contains("RTGS"))     return "net-banking";
        if (u.contains("IMPS"))     return "mobile-banking";
        if (u.contains("POS"))      return "pos-card";
        if (u.contains("PAYTM"))    return "paytm-app";
        if (u.contains("PHONEPE"))  return "phonepe-app";
        if (u.contains("GPAY"))     return "gpay-app";
        if (u.contains("INTEREST")) return "bank-system";
        return "trusted";
    }

    // ─── CSV line splitter (handles quoted commas) ────────────────

    private String[] splitCsvLine(String line) {
        List<String> parts = new ArrayList<>();
        boolean inQuote = false;
        StringBuilder sb = new StringBuilder();
        for (char c : line.toCharArray()) {
            if (c == '"') { inQuote = !inQuote; }
            else if (c == ',' && !inQuote) { parts.add(sb.toString()); sb.setLength(0); }
            else sb.append(c);
        }
        parts.add(sb.toString());
        return parts.toArray(new String[0]);
    }

    // ─── Safe cell string reader ──────────────────────────────────

    private String getCellStr(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING  -> cell.getStringCellValue().trim();
            case NUMERIC -> {
                double v = cell.getNumericCellValue();
                if (v == Math.floor(v)) yield String.valueOf((long) v);
                yield String.valueOf(v);
            }
            case BLANK   -> "";
            default      -> cell.toString().trim();
        };
    }

    // ─── SMS Parser ───────────────────────────────────────────────

    @PostMapping("/sms")
    public ResponseEntity<Map<String, Object>> parseSms(@RequestBody Map<String, Object> body) {
        String smsText = (String) body.get("smsText");
        Long   userId  = Long.valueOf(body.get("userId").toString());
        String userIp  = body.getOrDefault("userIp", "103.255.144.74").toString();

        logger.info("[TwinShield][SMS] userId={} sms={}", userId, smsText);

        try {
            double amount = extractAmount(smsText);
            if (amount <= 0) return ResponseEntity.badRequest()
                    .body(Map.of("error", "Could not extract amount from SMS"));

            String device = smsText.toUpperCase().contains("UPI") ? "mobile-upi" : "trusted";

            TransactionRequestDTO req = new TransactionRequestDTO();
            req.setUserId(userId);
            req.setAmount(amount);
            req.setDevice(device);
            req.setLocation(userIp);

            TransactionResponseDTO result = transactionService.processTransaction(req);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("parsed",       true);
            response.put("amount",       amount);
            response.put("riskLevel",    result.getRiskLevel().name());
            response.put("anomaly",      result.getAnomaly());
            response.put("reasons",      result.getAnomalyReasons());
            response.put("transactionId",result.getId());
            response.put("originalSms",  smsText);
            return ResponseEntity.ok(response);

        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private double extractAmount(String sms) {
        String cleaned = sms.replaceAll(",", "");
        java.util.regex.Pattern[] patterns = {
            java.util.regex.Pattern.compile("(?:INR|Rs\\.?|inr|rs\\.?)\\s*([0-9]+(?:\\.[0-9]{1,2})?)"),
            java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:INR|Rs|debited|credited)"),
            java.util.regex.Pattern.compile("(?:amount|amt)[:\\s]+([0-9]+(?:\\.[0-9]{1,2})?)"),
        };
        for (java.util.regex.Pattern p : patterns) {
            java.util.regex.Matcher m = p.matcher(cleaned);
            if (m.find()) {
                try { return Double.parseDouble(m.group(1)); }
                catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }
}
