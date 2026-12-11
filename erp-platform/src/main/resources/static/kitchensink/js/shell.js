// AI-generated educational example. Not production software.
(() => {
  const toggle = document.querySelector("[data-ks-sidebar-toggle]");
  const sidebar = document.getElementById("ks-sidebar");
  if (!toggle || !sidebar) return;

  const compactWidth = window.matchMedia("(min-width: 992px) and (max-width: 1199.98px)");
  try {
    const preference = window.localStorage.getItem("ks-sidebar-collapsed");
    if (preference === "true") document.body.classList.add("ks-sidebar-collapsed");
    if (preference === "false") document.body.classList.add("ks-sidebar-expanded");
  } catch (error) {
    console.warn("Sidebar preference could not be read; using the default layout.", error);
  }

  toggle.addEventListener("click", () => {
    if (window.matchMedia("(max-width: 991.98px)").matches) {
      const instance = window.bootstrap?.Offcanvas.getOrCreateInstance(sidebar);
      if (instance) instance.toggle();
      return;
    }

    document.body.classList.toggle("ks-sidebar-collapsed");
    document.body.classList.toggle("ks-sidebar-expanded", !document.body.classList.contains("ks-sidebar-collapsed"));
    try {
      window.localStorage.setItem("ks-sidebar-collapsed", String(document.body.classList.contains("ks-sidebar-collapsed")));
    } catch (error) {
      console.warn("Sidebar preference could not be saved.", error);
    }
  });

  sidebar.querySelectorAll("a").forEach((link) => {
    link.addEventListener("click", () => {
      if (window.matchMedia("(max-width: 991.98px)").matches && window.bootstrap?.Offcanvas) {
        window.bootstrap.Offcanvas.getOrCreateInstance(sidebar).hide();
        toggle.focus();
      }
    });
  });

  sidebar.addEventListener("hidden.bs.offcanvas", () => toggle.focus());
  if (compactWidth.matches && !document.body.classList.contains("ks-sidebar-expanded")) {
    document.body.classList.add("ks-sidebar-collapsed");
  }
  compactWidth.addEventListener("change", (event) => {
    if (event.matches && !document.body.classList.contains("ks-sidebar-expanded")) {
      document.body.classList.add("ks-sidebar-collapsed");
    }
  });
})();
