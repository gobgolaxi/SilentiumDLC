package me.everyone.silentium.client.api.notification;

final class Notification {
    private final String title;
    private final String message;
    private final NotificationType type;
    private final long durationMs;
    private final long createdAt;
    private double animation;

    Notification(String title, String message, NotificationType type, long durationMs) {
        this.title = title;
        this.message = message;
        this.type = type;
        this.durationMs = durationMs;
        this.createdAt = System.currentTimeMillis();
    }

    public String title() {
        return title;
    }

    public String message() {
        return message;
    }

    public NotificationType type() {
        return type;
    }

    public long durationMs() {
        return durationMs;
    }

    public long createdAt() {
        return createdAt;
    }

    public double animation() {
        return animation;
    }

    public void setAnimation(double animation) {
        this.animation = animation;
    }
}
