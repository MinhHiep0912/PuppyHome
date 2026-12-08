import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import App from "./App";
import { useAuth } from "./features/auth/useAuth";

vi.mock("./features/auth/useAuth", () => ({
  useAuth: vi.fn(),
}));

vi.mock("./features/auth/AdminLoginForm", () => ({
  AdminLoginForm: () => <div>Form đăng nhập Admin</div>,
}));

vi.mock("./features/admin-services/AdminServicesPage", () => ({
  AdminServicesPage: () => <div>Trang quản lý dịch vụ</div>,
}));

vi.mock("./features/news/AdminNewsPage", () => ({
  AdminNewsPage: () => <div>Trang quản lý tin tức</div>,
}));

vi.mock("./features/news/PublicNewsPage", () => ({
  PublicNewsPage: ({ basePath, slug }: { basePath: string; slug?: string }) => (
    <div>
      Tin tức {basePath} {slug ?? "danh sách"}
    </div>
  ),
}));

vi.mock("./features/service-requests/ServiceRequestsPage", () => ({
  ServiceRequestsPage: () => <div>Trang yêu cầu dịch vụ</div>,
}));

vi.mock("./features/complaints/ComplaintsPage", () => ({
  ComplaintsPage: ({ variant }: { variant: string }) => (
    <div>Trang danh sách khiếu nại ({variant})</div>
  ),
}));

vi.mock("./features/complaints/ComplaintDetailPage", () => ({
  ComplaintDetailPage: ({
    variant,
    complaintId,
  }: {
    variant: string;
    complaintId: number;
  }) => (
    <div>
      Trang chi tiết khiếu nại #{complaintId} ({variant})
    </div>
  ),
}));

vi.mock("./features/auth/authApi", () => ({
  registerCustomer: vi.fn(),
}));

vi.mock("./features/service-catalog/serviceApi", () => ({
  getPublishedServices: vi.fn().mockResolvedValue([]),
}));

const baseAuthState = {
  admin: null,
  customer: null,
  employee: null,
  isCheckingSession: false,
  error: null,
  login: vi.fn(),
  logout: vi.fn(),
  refreshSession: vi.fn(),
};

describe("admin service route access", () => {
  beforeEach(() => {
    window.history.replaceState({}, "", "/admin/services");
    vi.mocked(useAuth).mockReturnValue(baseAuthState);
  });

  it("requires a signed-in session", () => {
    render(<App />);
    expect(screen.getByText("Form đăng nhập Admin")).toBeInTheDocument();
    expect(screen.queryByText("Trang quản lý dịch vụ")).not.toBeInTheDocument();
  });

  it("denies authenticated users without ROLE_ADMIN", () => {
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "staff", authorities: ["ROLE_USER"] },
    });

    render(<App />);
    expect(
      screen.getByText("Tài khoản hiện tại không có quyền Admin."),
    ).toBeInTheDocument();
    expect(screen.queryByText("Trang quản lý dịch vụ")).not.toBeInTheDocument();
  });

  it("renders the service page for ROLE_ADMIN", () => {
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
    });

    render(<App />);
    expect(screen.getByText("Trang quản lý dịch vụ")).toBeInTheDocument();
  });

  it("renders the Service Request page for ROLE_ADMIN", () => {
    window.history.replaceState({}, "", "/admin/service-requests");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
    });

    render(<App />);
    expect(screen.getByText("Trang yêu cầu dịch vụ")).toBeInTheDocument();
  });

  it("renders the Admin News page for ROLE_ADMIN", () => {
    window.history.replaceState({}, "", "/admin/news");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
    });

    render(<App />);
    expect(screen.getByText("Trang quản lý tin tức")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Tin tức" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("allows Admin to read the public news route", () => {
    window.history.replaceState({}, "", "/news/sky-event");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
    });

    render(<App />);
    expect(screen.getByText("Tin tức /news sky-event")).toBeInTheDocument();
    expect(window.location.pathname).toBe("/news/sky-event");
  });
});

describe("guest and login shell separation", () => {
  beforeEach(() => {
    vi.mocked(useAuth).mockReturnValue(baseAuthState);
  });

  it("renders the guest home without login form or role shell", () => {
    window.history.replaceState({}, "", "/");
    render(<App />);
    expect(
      screen.getByRole("heading", { name: /Chăm sóc thú cưng/ }),
    ).toBeInTheDocument();
    expect(screen.queryByText("Form đăng nhập Admin")).not.toBeInTheDocument();
  });

  it("renders a separate login route", () => {
    window.history.replaceState({}, "", "/login");
    render(<App />);
    expect(screen.getByText("Form đăng nhập Admin")).toBeInTheDocument();
  });

  it("keeps the public services route in the Guest shell", () => {
    window.history.replaceState({}, "", "/services");
    render(<App />);

    expect(
      screen.getByRole("heading", { name: "Khám phá dịch vụ" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Dịch vụ & giá" })).toHaveAttribute(
      "aria-current",
      "page",
    );
    expect(document.querySelector(".customer-shell")).not.toBeInTheDocument();
  });

  it("renders public news list and detail routes", () => {
    window.history.replaceState({}, "", "/news/sky-event");
    render(<App />);
    expect(screen.getByText("Tin tức /news sky-event")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Tin tức" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("renders the Customer registration form", () => {
    window.history.replaceState({}, "", "/register");
    render(<App />);
    expect(
      screen.getByRole("heading", { name: "Đăng ký tài khoản Customer" }),
    ).toBeInTheDocument();
  });

  it("moves an Admin session from guest route to the Admin role shell", async () => {
    window.history.replaceState({}, "", "/");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
    });

    render(<App />);
    await waitFor(() => {
      expect(window.location.pathname).toBe("/admin/services");
    });
    expect(screen.getByText("Trang quản lý dịch vụ")).toBeInTheDocument();
  });

  it("moves a Customer session into the customer area shell", async () => {
    window.history.replaceState({}, "", "/");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      customer: {
        username: "customer@example.com",
        authorities: ["ROLE_CUSTOMER"],
      },
    });

    render(<App />);

    expect(
      screen.getByRole("heading", { name: "Chào mừng, customer@example.com" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Tài khoản" })).toHaveAttribute(
      "href",
      "/customer/account",
    );
    await waitFor(() => {
      expect(window.location.pathname).toBe("/customer/");
    });
  });

  it("renders customer section routes inside the customer shell", () => {
    window.history.replaceState({}, "", "/customer/account");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      customer: {
        username: "customer@example.com",
        authorities: ["ROLE_CUSTOMER"],
      },
    });

    render(<App />);

    expect(
      screen.getByRole("heading", { name: "Thông tin khách hàng" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Tài khoản" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("renders customer news detail inside the customer shell", () => {
    window.history.replaceState({}, "", "/customer/news/sky-event");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      customer: {
        username: "customer@example.com",
        authorities: ["ROLE_CUSTOMER"],
      },
    });

    render(<App />);
    expect(
      screen.getByText("Tin tức /customer/news sky-event"),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Tin tức" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("renders public news inside the Employee shell without redirecting", () => {
    window.history.replaceState({}, "", "/news/sky-event");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      employee: { username: "employee", authorities: ["ROLE_EMPLOYEE"] },
    });

    render(<App />);
    expect(screen.getByText("Tin tức /news sky-event")).toBeInTheDocument();
    expect(window.location.pathname).toBe("/news/sky-event");
    expect(screen.getByRole("link", { name: "Tin tức" })).toHaveAttribute(
      "aria-current",
      "page",
    );
  });

  it("routes complaint list and detail paths for each role", () => {
    const cases: Array<{
      path: string;
      role: "customer" | "admin" | "employee";
      auth: Record<string, unknown>;
      expected: string;
    }> = [
      {
        path: "/customer/complaints",
        role: "customer",
        auth: {
          customer: {
            username: "c@example.com",
            authorities: ["ROLE_CUSTOMER"],
          },
        },
        expected: "Trang danh sách khiếu nại (customer)",
      },
      {
        path: "/customer/complaints/5",
        role: "customer",
        auth: {
          customer: {
            username: "c@example.com",
            authorities: ["ROLE_CUSTOMER"],
          },
        },
        expected: "Trang chi tiết khiếu nại #5 (customer)",
      },
      {
        path: "/admin/complaints",
        role: "admin",
        auth: { admin: { username: "admin", authorities: ["ROLE_ADMIN"] } },
        expected: "Trang danh sách khiếu nại (admin)",
      },
      {
        path: "/admin/complaints/5",
        role: "admin",
        auth: { admin: { username: "admin", authorities: ["ROLE_ADMIN"] } },
        expected: "Trang chi tiết khiếu nại #5 (admin)",
      },
      {
        path: "/employee/complaints",
        role: "employee",
        auth: {
          employee: { username: "e", authorities: ["ROLE_EMPLOYEE"] },
        },
        expected: "Trang danh sách khiếu nại (employee)",
      },
      {
        path: "/employee/complaints/5",
        role: "employee",
        auth: {
          employee: { username: "e", authorities: ["ROLE_EMPLOYEE"] },
        },
        expected: "Trang chi tiết khiếu nại #5 (employee)",
      },
    ];

    for (const testCase of cases) {
      window.history.replaceState({}, "", testCase.path);
      vi.mocked(useAuth).mockReturnValue({
        ...baseAuthState,
        ...testCase.auth,
      });
      const { unmount } = render(<App />);
      expect(screen.getByText(testCase.expected)).toBeInTheDocument();
      unmount();
    }
  });

  it("keeps logout failure in the role shell and exposes its error", () => {
    window.history.replaceState({}, "", "/admin/services");
    vi.mocked(useAuth).mockReturnValue({
      ...baseAuthState,
      admin: { username: "admin", authorities: ["ROLE_ADMIN"] },
      error: "Đăng xuất không thành công.",
      logout: vi.fn().mockRejectedValue(new Error("logout failed")),
    });

    render(<App />);
    fireEvent.click(screen.getByRole("button", { name: "Tài khoản admin" }));
    expect(screen.getByText("Đăng xuất không thành công.")).toBeInTheDocument();
  });
});
