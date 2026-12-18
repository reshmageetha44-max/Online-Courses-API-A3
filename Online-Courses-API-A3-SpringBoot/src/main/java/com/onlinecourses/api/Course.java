package com.onlinecourses.api;

public class Course {
    private final long id;
    private String title;
    private String instructor;
    private String category;
    private double fee;
    private int durationHours;
    private boolean published;

    public Course(long id, String title, String instructor, String category,
                  double fee, int durationHours, boolean published) {
        this.id = id;
        this.title = title;
        this.instructor = instructor;
        this.category = category;
        this.fee = fee;
        this.durationHours = durationHours;
        this.published = published;
    }

    public long getId() { return id; }
    public String getTitle() { return title; }
    public String getInstructor() { return instructor; }
    public String getCategory() { return category; }
    public double getFee() { return fee; }
    public int getDurationHours() { return durationHours; }
    public boolean isPublished() { return published; }

    public void setTitle(String title) { this.title = title; }
    public void setInstructor(String instructor) { this.instructor = instructor; }
    public void setCategory(String category) { this.category = category; }
    public void setFee(double fee) { this.fee = fee; }
    public void setDurationHours(int durationHours) { this.durationHours = durationHours; }
    public void setPublished(boolean published) { this.published = published; }
}
