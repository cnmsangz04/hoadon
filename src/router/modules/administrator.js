export default {
  path: "/administrator",
  component: () => import("../../views/administrators/page.vue"), // layout admin
  meta: { requiresAdmin: true, title: "Khu vực admin" },
  children: [
    {
      path: "",
      name: "admin",
      component: () => import("../../views/administrators/index.vue"),
      meta: { requiresAdmin: true, title: "Thống kê mua gói hóa đơn" },
    },
    {
      path: "company/list",
      name: "admin-company-list",
      component: () => import("../../views/administrators/company/list.vue"),
      meta: { requiresAdmin: true, title: "Danh sách công ty" },
    },
    {
      path: "company-registration/list",
      name: "admin-company-registration-list",
      component: () => import("../../views/administrators/company-registration/list.vue"),
      meta: { requiresAdmin: true, title: "Duyệt đăng ký" },
    },
    {
      path: "buy-invoice/list",
      name: "admin-buy-invoice-list",
      component: () =>
        import("../../views/administrators/buy-invoice/list.vue"),
      meta: { requiresAdmin: true, title: "Mua hóa đơn" },
    },
    {
      path: "invoice-package/list",
      name: "admin-invoice-package-list",
      component: () =>
        import("../../views/administrators/invoice-package/list.vue"),
      meta: { requiresAdmin: true, title: "Quản lý gói hóa đơn" },
    },
    {
      path: "bank/list",
      name: "admin-bank-list",
      component: () => import("../../views/administrators/bank/list.vue"),
      meta: { requiresAdmin: true, title: "Ngân hàng" },
    },
    {
      path: "tax-authority/list",
      name: "admin-tax-authority-list",
      component: () =>
        import("../../views/administrators/tax-authority/list.vue"),
      meta: { requiresAdmin: true, title: "Cơ quan thuế" },
    },
    {
      path: "vat-rate/list",
      name: "admin-vat-rate-list",
      component: () => import("../../views/administrators/vat-rate/list.vue"),
      meta: { requiresAdmin: true, title: "Thuế suất" },
    },
    {
      path: "email-template/list",
      name: "admin-email-template-list",
      component: () =>
        import("../../views/administrators/email-template/list.vue"),
      meta: { requiresAdmin: true, title: "Mail Template" },
    },
    {
      path: "email-template/create",
      name: "admin-email-template-create",
      component: () =>
        import("../../views/administrators/email-template/create.vue"),
      meta: { requiresAdmin: true, title: "Add Template" },
    },
    {
      path: "email/mail-history",
      name: "admin-email-mail-history",
      component: () =>
        import("../../views/administrators/email/mail-history.vue"),
      meta: { requiresAdmin: true, title: "Lịch sử gửi mail" },
    },
    {
      path: "logs",
      name: "admin-logs",
      component: () => import("../../views/administrators/logs/list.vue"),
      meta: { requiresAdmin: true, title: "Log hệ thống" },
    },
    {
      path: "ai/knowledge",
      name: "admin-ai-knowledge",
      component: () => import("../../views/administrators/ai/knowledge.vue"),
      meta: { requiresAdmin: true, title: "Thư viện tài liệu AI" },
    },
    {
      path: "ai/knowledge/test",
      name: "admin-ai-knowledge-test",
      component: () => import("../../views/administrators/ai/knowledge-test.vue"),
      meta: { requiresAdmin: true, title: "Kiểm thử AI" },
    },
    {
      path: "ai/knowledge/categories",
      name: "admin-ai-knowledge-categories",
      component: () => import("../../views/administrators/ai/knowledge-categories.vue"),
      meta: { requiresAdmin: true, title: "Danh mục kiến thức" },
    },
    {
      path: "ai/settings",
      name: "admin-ai-settings",
      component: () => import("../../views/administrators/ai/settings.vue"),
      meta: { requiresAdmin: true, title: "Cấu hình AI" },
    },
    {
      path: "telegram/config",
      name: "admin-telegram-config",
      component: () =>
        import("../../views/administrators/telegram/config.vue"),
      meta: { requiresAdmin: true, title: "Cấu hình Telegram" },
    },
    {
      path: "daily-invoice-report/config",
      name: "admin-daily-invoice-report-config",
      component: () =>
        import("../../views/administrators/daily-invoice-report/config.vue"),
      meta: { requiresAdmin: true, title: "Báo cáo hóa đơn ngày" },
    },
    {
      path: "sessions/list",
      name: "admin-sessions",
      component: () =>
        import("../../views/settings/sessions/list.vue"),
      meta: { requiresAdmin: true, title: "Phiên đăng nhập" },
    },
    {
      path: "database",
      name: "admin-database",
      component: () =>
        import("../../views/administrators/database/index.vue"),
      meta: { requiresAdmin: true, title: "Dữ liệu database" },
    },
    {
      path: "form-invoice/designer",
      name: "admin-invoice-template-designer",
      component: () => import("../../views/customers/form-invoice/designer.vue"),
      meta: { title: "Thiết kế mẫu hóa đơn" }
    },
    {
      path: "form-invoice/fields",
      name: "admin-invoice-template-fields",
      component: () =>
        import("../../views/administrators/form-invoice/fields.vue"),
      meta: { requiresAdmin: true, title: "Phần tử mẫu hóa đơn" },
    },
    {
      path: "form-invoice/list",
      name: "admin-form-invoice-list",
      component: () =>
        import("../../views/administrators/form-invoice/list.vue"),
      meta: { requiresAdmin: true, title: "Mẫu hóa đơn" },
    },
    {
      path: "form-invoice/create",
      name: "admin-form-invoice-create",
      component: () =>
        import("../../views/administrators/form-invoice/create.vue"),
      meta: { requiresAdmin: true, title: "Tạo mẫu hóa đơn" },
    },
    {
      path: "form-invoice/:id/edit",
      name: "admin-form-invoice-edit",
      component: () =>
        import("../../views/administrators/form-invoice/create.vue"),
      meta: { requiresAdmin: true, title: "Cập nhật mẫu hóa đơn" },
    },
    {
      path: "access-control",
      name: "admin-access-control",
      component: () =>
        import("../../views/administrators/access-control/index.vue"),
      meta: { requiresAdmin: true, title: "Quản lý phân quyền" },
      children: [
        {
          path: "permissions/list",
          name: "admin-permissions-list",
          component: () =>
            import(
              "../../views/administrators/access-control/permissions/list.vue"
            ),
          meta: { requiresAdmin: true, title: "Quyền" },
        },
        {
          path: "permission-categories/list",
          name: "admin-permission-categories-list",
          component: () =>
            import(
              "../../views/administrators/access-control/permission-categories/list.vue"
            ),
          meta: { requiresAdmin: true, title: "Nhóm quyền" },
        },
      ],
    },
  ],
};
