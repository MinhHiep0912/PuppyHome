import { describe, expect, it } from "vitest";
import { notificationHref, notificationTypeLabel } from "./notification";

describe("notification helpers", () => {
  it("labels every allowed notification type", () => {
    expect(notificationTypeLabel("SYSTEM")).toBe("Hệ thống");
    expect(notificationTypeLabel("TASK")).toBe("Công việc");
    expect(notificationTypeLabel("REQUEST")).toBe("Yêu cầu dịch vụ");
    expect(notificationTypeLabel("COMPLAINT")).toBe("Khiếu nại");
    expect(notificationTypeLabel("FULFILLMENT")).toBe("Bù ngày");
    expect(notificationTypeLabel("NEWS")).toBe("Tin tức");
  });

  it("maps message refs to role-aware links", () => {
    expect(notificationHref("service-request:12", "/admin")).toBe(
      "/admin/service-requests",
    );
    expect(notificationHref("service-request:12", "/employee")).toBe(
      "/employee/tasks",
    );
    expect(notificationHref("task:5", "/admin")).toBe("/admin/tasks");
    expect(notificationHref("task:5", "/customer")).toBeNull();
    expect(notificationHref("complaint:8", "/customer")).toBe(
      "/customer/complaints/8",
    );
    expect(notificationHref("news:abc", "/admin")).toBe("/news/abc");
    expect(notificationHref("news:abc", "/customer")).toBe(
      "/customer/news/abc",
    );
    expect(notificationHref("review:3", "/admin")).toBe("/admin/reviews");
    expect(notificationHref("review:3", "/customer")).toBe(
      "/customer/service-requests",
    );
    expect(notificationHref("review:3", "/employee")).toBeNull();
    expect(notificationHref("service:3", "/admin")).toBeNull();
    expect(notificationHref("employee:2", "/admin")).toBeNull();
    expect(notificationHref("game-account:4", "/customer")).toBeNull();
  });

  it("returns null for missing or malformed refs", () => {
    expect(notificationHref(null, "/admin")).toBeNull();
    expect(notificationHref("", "/admin")).toBeNull();
    expect(notificationHref("no-separator", "/admin")).toBeNull();
    expect(notificationHref(":value", "/admin")).toBeNull();
    expect(notificationHref("unknown:1", "/admin")).toBeNull();
  });
});
