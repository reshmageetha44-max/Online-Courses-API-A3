package com.onlinecourses.api;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
public class CourseService {
    private static final List<String> CATEGORIES =
            List.of("Programming", "Design", "Data", "Business", "Marketing");

    // LinkedHashMap preserves creation order. It is deliberately in-memory only.
    private final Map<Long, Course> courses = new LinkedHashMap<>();
    private final AtomicLong nextId = new AtomicLong(1);

    public List<String> getCategories() {
        return CATEGORIES;
    }

    public synchronized Course create(CourseInput input) {
        long id = nextId.getAndIncrement();
        Course course = input.toCourse(id);
        courses.put(id, course);
        return course;
    }

    public synchronized Optional<Course> findById(long id) {
        return Optional.ofNullable(courses.get(id));
    }

    public synchronized Optional<Course> findByRawId(String rawId) {
        try {
            return findById(Long.parseLong(rawId));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    public synchronized Optional<Course> replace(String rawId, CourseInput input) {
        Optional<Course> existing = findByRawId(rawId);
        if (existing.isEmpty()) return Optional.empty();

        Course replacement = input.toCourse(existing.get().getId());
        courses.put(replacement.getId(), replacement);
        return Optional.of(replacement);
    }

    public synchronized Optional<Course> patch(String rawId, Map<String, Object> fields) {
        Optional<Course> found = findByRawId(rawId);
        if (found.isEmpty()) return Optional.empty();

        Course old = found.get();
        Course updated = new Course(
                old.getId(),
                (String) fields.getOrDefault("title", old.getTitle()),
                (String) fields.getOrDefault("instructor", old.getInstructor()),
                (String) fields.getOrDefault("category", old.getCategory()),
                fields.containsKey("fee") ? ((Number) fields.get("fee")).doubleValue() : old.getFee(),
                fields.containsKey("durationHours") ? ((Number) fields.get("durationHours")).intValue() : old.getDurationHours(),
                fields.containsKey("published") ? (Boolean) fields.get("published") : old.isPublished()
        );
        courses.put(updated.getId(), updated);
        return Optional.of(updated);
    }

    public synchronized boolean delete(String rawId) {
        try {
            return courses.remove(Long.parseLong(rawId)) != null;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public synchronized List<Course> list(String search, String category, Boolean published,
                                          Double minFee, Double maxFee, String sort, String order) {
        List<Course> result = new ArrayList<>(courses.values());

        if (category != null) result.removeIf(c -> !c.getCategory().equals(category));
        if (published != null) result.removeIf(c -> c.isPublished() != published);
        if (minFee != null) result.removeIf(c -> c.getFee() < minFee);
        if (maxFee != null) result.removeIf(c -> c.getFee() > maxFee);

        if (search != null && !search.isEmpty()) {
            String term = search.toLowerCase(Locale.ROOT);
            result.removeIf(c ->
                    !c.getTitle().toLowerCase(Locale.ROOT).contains(term) &&
                    !c.getInstructor().toLowerCase(Locale.ROOT).contains(term));
        }

        if (sort != null) {
            Comparator<Course> comparator = switch (sort) {
                case "title" -> Comparator.comparing(c -> c.getTitle().toLowerCase(Locale.ROOT));
                case "fee" -> Comparator.comparingDouble(Course::getFee);
                case "durationHours" -> Comparator.comparingInt(Course::getDurationHours);
                default -> throw new IllegalArgumentException("Invalid sort field");
            };
            if ("desc".equals(order)) comparator = comparator.reversed();
            result.sort(comparator);
        }

        return result;
    }

    public record CourseInput(String title, String instructor, String category,
                              double fee, int durationHours, boolean published) {
        public Course toCourse(long id) {
            return new Course(id, title, instructor, category, fee, durationHours, published);
        }
    }
}
