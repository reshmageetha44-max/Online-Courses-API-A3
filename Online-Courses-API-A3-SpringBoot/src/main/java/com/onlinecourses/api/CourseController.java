package com.onlinecourses.api;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/courses")
public class CourseController {
    private static final Set<String> FIELDS =
            Set.of("title", "instructor", "category", "fee", "durationHours", "published");

    private final CourseService service;

    public CourseController(CourseService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody(required = false) JsonNode body) {
        ValidationResult validation = validate(body, true);
        if (validation.error != null) return error(HttpStatus.BAD_REQUEST, validation.error);
        CourseService.CourseInput input = toInput(validation.values);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(input));
    }

    @GetMapping
    public ResponseEntity<?> list(
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String limit,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String published,
            @RequestParam(required = false) String minFee,
            @RequestParam(required = false) String maxFee,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        Integer pageNumber = parsePositiveInteger(page, 1);
        Integer pageSize = parsePositiveInteger(limit, 10);
        if (pageNumber == null) return error(HttpStatus.BAD_REQUEST, "page must be a positive integer");
        if (pageSize == null || pageSize > 50) return error(HttpStatus.BAD_REQUEST, "limit must be from 1 to 50");

        if (category != null && !service.getCategories().contains(category))
            return error(HttpStatus.BAD_REQUEST, "Invalid category");

        Boolean publishedValue = null;
        if (published != null) {
            if (!published.equals("true") && !published.equals("false"))
                return error(HttpStatus.BAD_REQUEST, "published must be true or false");
            publishedValue = Boolean.valueOf(published);
        }

        Double min = parseOptionalNumber(minFee);
        Double max = parseOptionalNumber(maxFee);
        if ((minFee != null && min == null) || (maxFee != null && max == null))
            return error(HttpStatus.BAD_REQUEST, "minFee and maxFee must be numbers");

        if (sort != null && !Set.of("title", "fee", "durationHours").contains(sort))
            return error(HttpStatus.BAD_REQUEST, "Invalid sort field");
        if (order != null && !order.equals("asc") && !order.equals("desc"))
            return error(HttpStatus.BAD_REQUEST, "order must be asc or desc");

        List<Course> matching;
        if (min != null && max != null && min > max) {
            matching = List.of();
        } else {
            matching = service.list(search, category, publishedValue, min, max, sort, order);
        }

        int total = matching.size();
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / pageSize);
        long fromLong = (long) (pageNumber - 1) * pageSize;
        List<Course> data = fromLong >= total ? List.of() :
                matching.subList((int) fromLong, Math.min((int) fromLong + pageSize, total));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("data", data);
        response.put("page", pageNumber);
        response.put("limit", pageSize);
        response.put("total", total);
        response.put("totalPages", totalPages);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getOne(@PathVariable String id) {
        return service.findByRawId(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "Record not found"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> replace(@PathVariable String id, @RequestBody(required = false) JsonNode body) {
        if (service.findByRawId(id).isEmpty())
            return error(HttpStatus.NOT_FOUND, "Record not found");

        ValidationResult validation = validate(body, true);
        if (validation.error != null) return error(HttpStatus.BAD_REQUEST, validation.error);

        return service.replace(id, toInput(validation.values))
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "Record not found"));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<?> patch(@PathVariable String id, @RequestBody(required = false) JsonNode body) {
        if (service.findByRawId(id).isEmpty())
            return error(HttpStatus.NOT_FOUND, "Record not found");
        if (body == null || !body.isObject())
            return error(HttpStatus.BAD_REQUEST, "Request body must be a JSON object");

        Map<String, Object> values = new HashMap<>();
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (FIELDS.contains(name)) {
                JsonNode value = body.get(name);
                String problem = validateOne(name, value, values);
                if (problem != null) return error(HttpStatus.BAD_REQUEST, problem);
            }
        }
        if (values.isEmpty())
            return error(HttpStatus.BAD_REQUEST, "At least one recognised field is required");

        return service.patch(id, values)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "Record not found"));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        if (!service.delete(id)) return error(HttpStatus.NOT_FOUND, "Record not found");
        return ResponseEntity.noContent().build();
    }

    private ValidationResult validate(JsonNode body, boolean requireAll) {
        if (body == null || !body.isObject())
            return new ValidationResult(null, "Request body must be a JSON object");

        Map<String, Object> values = new HashMap<>();
        for (String field : FIELDS) {
            if (!body.has(field)) {
                if (requireAll) return new ValidationResult(null, field + " is required");
                continue;
            }
            String problem = validateOne(field, body.get(field), values);
            if (problem != null) return new ValidationResult(null, problem);
        }
        return new ValidationResult(values, null);
    }

    private String validateOne(String field, JsonNode node, Map<String, Object> values) {
        if (node == null || node.isNull()) return field + " has an invalid value";

        switch (field) {
            case "title":
            case "instructor": {
                if (!node.isTextual()) return field + " must be a string";
                String value = node.asText().trim();
                int min = field.equals("title") ? 3 : 2;
                int max = field.equals("title") ? 60 : 40;
                if (value.length() < min || value.length() > max)
                    return field + " must be between " + min + " and " + max + " characters";
                values.put(field, value);
                break;
            }
            case "category":
                if (!node.isTextual() || !service.getCategories().contains(node.asText()))
                    return "category must be a valid category";
                values.put(field, node.asText());
                break;
            case "fee":
                if (!node.isNumber() || !Double.isFinite(node.doubleValue()) ||
                        node.doubleValue() <= 0 || node.doubleValue() > 200000)
                    return "fee must be greater than 0 and at most 200000";
                values.put(field, node.doubleValue());
                break;
            case "durationHours":
                if (!node.isIntegralNumber() || node.longValue() < 1 || node.longValue() > 1000)
                    return "durationHours must be a whole number from 1 to 1000";
                values.put(field, node.intValue());
                break;
            case "published":
                if (!node.isBoolean()) return "published must be a boolean";
                values.put(field, node.booleanValue());
                break;
            default:
                break;
        }
        return null;
    }

    private CourseService.CourseInput toInput(Map<String, Object> values) {
        return new CourseService.CourseInput(
                (String) values.get("title"),
                (String) values.get("instructor"),
                (String) values.get("category"),
                ((Number) values.get("fee")).doubleValue(),
                ((Number) values.get("durationHours")).intValue(),
                (Boolean) values.get("published")
        );
    }

    private Integer parsePositiveInteger(String value, int defaultValue) {
        if (value == null) return defaultValue;
        if (!value.matches("[0-9]+")) return null;
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Double parseOptionalNumber(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            double parsed = Double.parseDouble(value);
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

    private record ValidationResult(Map<String, Object> values, String error) {}
}
