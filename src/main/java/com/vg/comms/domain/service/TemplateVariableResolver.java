package com.vg.comms.domain.service;

import com.vg.comms.application.port.out.EnrollmentClient;
import com.vg.comms.application.port.out.UserServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TemplateVariableResolver {

    private static final Logger log = LoggerFactory.getLogger(TemplateVariableResolver.class);
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\{([^}]+)\\}");
    private static final Set<String> RESOLVABLE = Set.of(
            "alumno", "nombre", "apellido", "email", "telefono",
            "fecha", "hora", "institucion",
            "curso", "grado", "seccion"
    );

    private static final Set<String> USER_KEYS = Set.of("alumno", "nombre", "apellido", "email", "telefono");
    private static final Set<String> ENROLLMENT_KEYS = Set.of("curso", "grado", "seccion");

    private final UserServiceClient userClient;
    private final EnrollmentClient enrollmentClient;

    public TemplateVariableResolver(UserServiceClient userClient, EnrollmentClient enrollmentClient) {
        this.userClient = userClient;
        this.enrollmentClient = enrollmentClient;
    }

    public Mono<Map<String, String>> resolve(UUID destinatarioId, String bodyTemplate,
                                              Map<String, String> userProvided) {
        Set<String> needed = extractVariables(bodyTemplate);
        if (needed.isEmpty() || !hasResolvable(needed)) {
            return Mono.just(userProvided != null ? new HashMap<>(userProvided) : new HashMap<>());
        }

        Map<String, String> result = new HashMap<>();
        if (userProvided != null) {
            result.putAll(userProvided);
        }

        addLocals(needed, result);

        return resolveFromUser(needed, result, destinatarioId)
                .then(resolveFromEnrollment(needed, result, destinatarioId))
                .thenReturn(result);
    }

    public Mono<Map<String, String>> resolve(UUID destinatarioId, String bodyTemplate,
                                              Map<String, String> userProvided, UUID studentIdOverride) {
        Set<String> needed = extractVariables(bodyTemplate);
        if (needed.isEmpty() || !hasResolvable(needed)) {
            return Mono.just(userProvided != null ? new HashMap<>(userProvided) : new HashMap<>());
        }

        Map<String, String> result = new HashMap<>();
        if (userProvided != null) {
            result.putAll(userProvided);
        }

        addLocals(needed, result);

        return resolveFromUser(needed, result, destinatarioId)
                .then(resolveFromEnrollment(needed, result, studentIdOverride))
                .thenReturn(result);
    }

    private Set<String> extractVariables(String bodyTemplate) {
        Set<String> variables = new HashSet<>();
        if (bodyTemplate == null) return variables;
        Matcher matcher = VARIABLE_PATTERN.matcher(bodyTemplate);
        while (matcher.find()) {
            variables.add(matcher.group(1));
        }
        return variables;
    }

    private boolean hasResolvable(Set<String> variables) {
        for (String v : variables) {
            if (RESOLVABLE.contains(v)) return true;
        }
        return false;
    }

    private void addLocals(Set<String> needed, Map<String, String> result) {
        if (needed.contains("institucion") && !result.containsKey("institucion")) {
            result.put("institucion", "Edunova");
        }
        if (needed.contains("fecha") && !result.containsKey("fecha")) {
            result.put("fecha", LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        if (needed.contains("hora") && !result.containsKey("hora")) {
            result.put("hora", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        }
    }

    private Mono<Void> resolveFromUser(Set<String> needed, Map<String, String> result, UUID userId) {
        Set<String> missingUserVars = new HashSet<>(USER_KEYS);
        missingUserVars.retainAll(needed);
        missingUserVars.removeAll(result.keySet());

        if (missingUserVars.isEmpty()) return Mono.empty();

        return userClient.obtenerUsuario(userId)
                .doOnNext(userData -> {
                    for (String var : missingUserVars) {
                        String value = extractUserField(var, userData);
                        if (value != null) {
                            result.put(var, value);
                        }
                    }
                })
                .then()
                .onErrorResume(e -> {
                    log.warn("Error al obtener usuario {}: {}", userId, e.getMessage());
                    return Mono.empty();
                });
    }

    private Mono<Void> resolveFromEnrollment(Set<String> needed, Map<String, String> result, UUID studentId) {
        Set<String> missingEnrollVars = new HashSet<>(ENROLLMENT_KEYS);
        missingEnrollVars.retainAll(needed);
        missingEnrollVars.removeAll(result.keySet());

        if (missingEnrollVars.isEmpty()) return Mono.empty();

        return enrollmentClient.obtenerMatriculaEstudiante(studentId)
                .doOnNext(enrollmentData -> {
                    for (String var : missingEnrollVars) {
                        String value = extractEnrollmentField(var, enrollmentData);
                        if (value != null) {
                            result.put(var, value);
                        }
                    }
                })
                .then()
                .onErrorResume(e -> {
                    log.warn("Error al obtener matrícula para {}: {}", studentId, e.getMessage());
                    return maybeResolveFromParent(needed, result, studentId);
                });
    }

    private Mono<Void> maybeResolveFromParent(Set<String> needed, Map<String, String> result, UUID parentId) {
        Set<String> missingEnrollVars = new HashSet<>(ENROLLMENT_KEYS);
        missingEnrollVars.retainAll(needed);
        missingEnrollVars.removeAll(result.keySet());

        if (missingEnrollVars.isEmpty()) return Mono.empty();

        return userClient.obtenerHijosDePadre(parentId)
                .flatMapMany(Flux::fromIterable)
                .next()
                .flatMap(firstChild -> enrollmentClient.obtenerMatriculaEstudiante(firstChild)
                        .doOnNext(enrollmentData -> {
                            for (String var : missingEnrollVars) {
                                String value = extractEnrollmentField(var, enrollmentData);
                                if (value != null) {
                                    result.put(var, value);
                                }
                            }
                        })
                        .then())
                .onErrorResume(e -> {
                    log.warn("Error al resolver matrícula desde padre {}: {}", parentId, e.getMessage());
                    return Mono.empty();
                });
    }

    private String extractUserField(String var, Map<String, Object> data) {
        return switch (var) {
            case "alumno" -> {
                String full = asString(data.get("fullName"));
                if (full != null) yield full;
                String f = asString(data.get("firstName"));
                String l = asString(data.get("lastName"));
                if (f != null && l != null) yield f + " " + l;
                String n = asString(data.get("nombre"));
                if (n != null) yield n;
                String a = asString(data.get("apellido"));
                if (f != null && a != null) yield f + " " + a;
                yield null;
            }
            case "nombre" -> {
                String f = asString(data.get("firstName"));
                if (f != null) yield f;
                String n = asString(data.get("nombre"));
                if (n != null) yield n.contains(" ") ? n.split(" ")[0] : n;
                yield null;
            }
            case "apellido" -> {
                String l = asString(data.get("lastName"));
                if (l != null) yield l;
                String a = asString(data.get("apellido"));
                if (a != null) yield a;
                String n = asString(data.get("nombre"));
                if (n != null && n.contains(" ")) yield n.substring(n.indexOf(' ') + 1);
                yield null;
            }
            case "email" -> asString(data.get("email"));
            case "telefono" -> {
                String t = asString(data.get("telefono"));
                if (t != null) yield t;
                yield asString(data.get("phone"));
            }
            default -> null;
        };
    }

    private String extractEnrollmentField(String var, Map<String, Object> data) {
        return switch (var) {
            case "curso" -> {
                String c = asString(data.get("curso"));
                if (c != null) yield c;
                String g = asString(data.get("gradeName"));
                if (g != null) yield g;
                String s = asString(data.get("sectionName"));
                if (s != null) yield g != null ? g + " - " + s : s;
                yield asString(data.get("grade"));
            }
            case "grado" -> {
                String g = asString(data.get("gradeName"));
                if (g != null) yield g;
                yield asString(data.get("grade"));
            }
            case "seccion" -> asString(data.get("sectionName"));
            default -> null;
        };
    }

    private String asString(Object value) {
        if (value == null) return null;
        if (value instanceof String s) return s.isBlank() ? null : s;
        return value.toString();
    }
}
