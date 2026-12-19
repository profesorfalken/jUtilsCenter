package org.jutils.center.i18n;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/**
 * Translation of the static labels that still live in the pages.
 * Collector technical data (names, commands, details) is left untouched.
 */
public final class UiText {

    private static final Map<String, String> ES = load();
    private static final java.util.regex.Pattern COUNTS = java.util.regex.Pattern.compile("(\\d+) passed  ·  (\\d+) review  ·  (\\d+) failed  ·  (\\d+) unknown(?:  ·  (\\d+) N/A)?");
    private static final java.util.regex.Pattern FAILED_CHECKS = java.util.regex.Pattern.compile("(\\d+) failed check\\(s\\). Review the detail column before making changes\\.");
    private static final java.util.regex.Pattern REVIEW_CHECKS = java.util.regex.Pattern.compile("(\\d+) check\\(s\\) need review; the system is not necessarily compromised\\.");
    private static final java.util.regex.Pattern CPU_REASON = java.util.regex.Pattern.compile("^CPU (\\d+)%$");
    private static final java.util.regex.Pattern MEMORY_REASON = java.util.regex.Pattern.compile("^Memory (\\d+)% used$");
    private static final java.util.regex.Pattern STORAGE_REASON = java.util.regex.Pattern.compile("^Storage (\\d+)% used$");
    private static final java.util.regex.Pattern PACKAGE_REASON = java.util.regex.Pattern.compile("^Package (\\d+) °C$");
    private static final java.util.regex.Pattern PRESSURE_REASON = java.util.regex.Pattern.compile("^Memory pressure (some|full) ≥ (\\d+)%$");
    private static final java.util.regex.Pattern SWAP_REASON = java.util.regex.Pattern.compile("^Swap ≥ (\\d+)% used$");
    private static final java.util.regex.Pattern DATA_WARN_REASON = java.util.regex.Pattern.compile("^Data: (\\d+) collector warning\\(s\\)$");
    private static final java.util.regex.Pattern SEC_UNVERIFIED_REASON = java.util.regex.Pattern.compile("^Security: (\\d+) check\\(s\\) could not be verified$");

    private UiText() {
    }

    public static String t(String english) {
        if (english == null || !"es".equals(I18n.locale().getLanguage())) return english;
        String exact = ES.get(english);
        if (exact != null) return exact;
        if (english.startsWith("UPDATED ")) return "ACTUALIZADO " + english.substring("UPDATED ".length());
        if (english.startsWith("CHECKED ")) return "COMPROBADO " + english.substring("CHECKED ".length());
        java.util.regex.Matcher counts = java.util.regex.Pattern
                .compile("(\\d+) passed  ·  (\\d+) review  ·  (\\d+) failed  ·  (\\d+) unknown(?:  ·  (\\d+) N/A)?")
                .matcher(english);
        if (counts.matches()) {
            return counts.group(1) + " correctos  ·  " + counts.group(2) + " revisar  ·  "
                    + counts.group(3) + " fallos  ·  " + counts.group(4) + " desconocidos"
                    + (counts.group(5) == null ? "" : "  ·  " + counts.group(5) + " N/D");
        }
        java.util.regex.Matcher failed = java.util.regex.Pattern
                .compile("(\\d+) failed check\\(s\\). Review the detail column before making changes\\.")
                .matcher(english);
        if (failed.matches()) {
            return failed.group(1) + " comprobación(es) fallaron. Revisar el detalle antes de cambiar nada.";
        }
        java.util.regex.Matcher review = java.util.regex.Pattern
                .compile("(\\d+) check\\(s\\) need review; the system is not necessarily compromised\\.")
                .matcher(english);
        if (review.matches()) {
            return review.group(1) + " comprobación(es) requieren revisión; el sistema no está necesariamente comprometido.";
        }
        if (english.startsWith("No failures reported, but ")) {
            return "No se informaron fallos, pero " + english.substring("No failures reported, but ".length())
                    .replace("check(s) could not be verified; see the detail column.",
                            "comprobación(es) no se pudieron verificar; ver el detalle.");
        }
        java.util.regex.Matcher reason;
        if ((reason = CPU_REASON.matcher(english)).matches()) return "CPU " + reason.group(1) + "%";
        if ((reason = MEMORY_REASON.matcher(english)).matches()) return "Memoria " + reason.group(1) + "% usado";
        if ((reason = STORAGE_REASON.matcher(english)).matches()) return "Almacenamiento " + reason.group(1) + "% usado";
        if ((reason = PACKAGE_REASON.matcher(english)).matches()) return "Paquete " + reason.group(1) + " °C";
        if ((reason = PRESSURE_REASON.matcher(english)).matches()) {
            return "Presión de memoria " + ("some".equals(reason.group(1)) ? "parcial" : "total")
                    + " ≥ " + reason.group(2) + "%";
        }
        if ((reason = SWAP_REASON.matcher(english)).matches()) return "Swap ≥ " + reason.group(1) + "% usado";
        if ((reason = DATA_WARN_REASON.matcher(english)).matches()) {
            return "Datos: " + reason.group(1) + " aviso(s) del colector";
        }
        if ((reason = SEC_UNVERIFIED_REASON.matcher(english)).matches()) {
            return "Seguridad: " + reason.group(1) + " comprobación(es) no se pudieron verificar";
        }
        java.util.regex.Matcher ageReason;
        if ((ageReason = java.util.regex.Pattern.compile("^Data: snapshot is (\\d+) s old$").matcher(english)).matches()) {
            return "Datos: la instantánea tiene " + ageReason.group(1) + " s de antigüedad";
        }
        if ((ageReason = java.util.regex.Pattern.compile("^Data: security checks are (\\d+) s old$").matcher(english)).matches()) {
            return "Datos: las comprobaciones de seguridad tienen " + ageReason.group(1) + " s de antigüedad";
        }
        if ((ageReason = java.util.regex.Pattern.compile("^Data: software data is (\\d+) s old$").matcher(english)).matches()) {
            return "Datos: los datos de software tienen " + ageReason.group(1) + " s de antigüedad";
        }
        java.util.regex.Matcher pendingPkgs = java.util.regex.Pattern.compile("^(\\d+) package\\(s\\) pending$").matcher(english);
        if (pendingPkgs.matches()) {
            return pendingPkgs.group(1) + " paquete(s) pendiente(s)";
        }
        if (english.equals("Data: collector failed")) return "Datos: el colector falló";
        java.util.regex.Matcher ofGib = java.util.regex.Pattern.compile("^of ([\\d.,]+) GiB$").matcher(english);
        if (ofGib.matches()) return "de " + ofGib.group(1) + " GiB";
        java.util.regex.Matcher memPct = java.util.regex.Pattern.compile("^([\\d.,]+)% of memory$").matcher(english);
        if (memPct.matches()) return memPct.group(1) + "% de memoria";

        if (english.startsWith("PERFORMANCE ")) {
            return "RENDIMIENTO " + switch (english.substring("PERFORMANCE ".length())) {
                case "WATCH" -> "EN VIGILANCIA";
                case "DEGRADED" -> "DEGRADADO";
                case "CRITICAL" -> "CRÍTICO";
                case "UNKNOWN" -> "DESCONOCIDO";
                default -> level(english.substring("PERFORMANCE ".length()));
            };
        }
        if (english.startsWith("SECURITY ")) {
            return "SEGURIDAD " + switch (english.substring("SECURITY ".length())) {
                case "PASS" -> "APTO";
                case "PASS_WITH_GAPS" -> "APTO CON HUECOS";
                case "REVIEW" -> "EN REVISIÓN";
                case "ACTION" -> "REQUIERE ACCIÓN";
                case "UNKNOWN" -> "DESCONOCIDA";
                default -> level(english.substring("SECURITY ".length()));
            };
        }
        if (english.startsWith("DATA ")) {
            String value = english.substring("DATA ".length());
            return switch (value) {
                case "COMPLETE" -> "DATOS COMPLETOS";
                case "PARTIAL" -> "DATOS PARCIALES";
                case "STALE" -> "DATOS OBSOLETOS";
                case "ERROR" -> "DATOS CON ERROR";
                case "LOADING" -> "CARGANDO DATOS";
                default -> "DATOS " + level(value);
            };
        }
        if (english.startsWith("Security hardening not applicable: ")) {
            return "Hueco de hardening de seguridad: " + english.substring("Security hardening not applicable: ".length())
                    .replace("not present in demo", "no presente en la demo")
                    .replace("no TPM reported by this platform", "esta plataforma no reporta TPM")
                    .replace("module not exposed", "módulo no expuesto")
                    .replace("not mounted or not present", "no montado o no presente");
        }
        if (english.startsWith("Security: ")) {
            return "Seguridad: " + english.substring("Security: ".length());
        }
        if (english.startsWith("Open Security")) return "Abrir Seguridad (F9)";
        if (english.startsWith("Open CPU")) return "Abrir CPU (F2)";
        if (english.startsWith("Open Diagnostics")) return "Abrir Diagnóstico (F10)";
        return english;
    }

    private static String level(String value) {
        return switch (value) {
            case "NOMINAL" -> "NOMINAL";
            case "WATCH" -> "VIGILAR";
            case "DEGRADED" -> "DEGRADADO";
            case "CRITICAL" -> "CRÍTICO";
            case "UNKNOWN" -> "DESCONOCIDO";
            case "COMPLETE" -> "COMPLETO";
            case "PARTIAL" -> "PARCIAL";
            case "STALE" -> "OBSOLETO";
            case "ERROR" -> "ERROR";
            case "REVIEW" -> "REVISAR";
            case "ACTION" -> "ACCIÓN";
            case "PASS" -> "APTO";
            case "PASS_WITH_GAPS" -> "APTO CON HUECOS";
            default -> value;
        };
    }

    public static void localize(Node node) {
        if (node == null || !"es".equals(I18n.locale().getLanguage())) return;
        if (node instanceof TableView<?> table) {
            for (TableColumn<?, ?> column : table.getColumns()) {
                column.setText(t(column.getText()));
            }
            if (table.getPlaceholder() != null) {
                localize(table.getPlaceholder());
            }
            for (Node cell : table.lookupAll(".table-cell")) {
                localize(cell);
            }
            return;
        }
        if (node instanceof TableCell<?, ?> cell) {
            String value = cell.getText();
            if (value != null && ES.containsKey(value)) {
                cell.setText(t(value));
            }
            return;
        }
        if (node instanceof javafx.scene.text.Text textNode) {
            String current = textNode.getText();
            String translated = current == null ? null : t(current);
            if (translated != null && !translated.equals(current)) {
                textNode.setText(translated);
            }
            return;
        }
        if (node instanceof Labeled labeled) {
            String current = labeled.getText();
            String translated = current == null ? null : t(current);
            if (translated != null && !translated.equals(current)) {
                labeled.setText(translated);
            }
        }
        if (node instanceof TextField field) {
            if (field.getPromptText() != null) {
                String current = field.getPromptText();
                String translated = t(current);
                if (!translated.equals(current)) {
                    field.setPromptText(translated);
                }
            }
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                localize(child);
            }
        }
    }

    private static Map<String, String> load() {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = UiText.class.getResourceAsStream("/org/jutils/center/i18n/ui-es.tsv")) {
            if (in == null) return map;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    int tab = line.indexOf('\t');
                    if (tab > 0) {
                        map.put(line.substring(0, tab), line.substring(tab + 1));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return Map.copyOf(map);
    }
}
