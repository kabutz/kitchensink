/* SPDX-License-Identifier: AGPL-3.0-or-later */
// AI-generated educational example. Not production software.
(() => {
  document.documentElement.classList.remove("no-js");

  const responsiveTableViewport = window.matchMedia("(max-width: 991.98px)");
  const tables = document.querySelectorAll(
    ".ks-main table:not(.table-responsive table), body > main table:not(.table-responsive table)"
  );
  const updateScrollableTables = () => {
    tables.forEach((table) => {
      const needsScroll = responsiveTableViewport.matches && table.scrollWidth > table.clientWidth;
      if (needsScroll) {
        if (!table.hasAttribute("tabindex")) {
          table.setAttribute("tabindex", "0");
          table.dataset.ksResponsiveTableTabindex = "true";
        }
        if (!table.hasAttribute("aria-label") && !table.hasAttribute("aria-labelledby")) {
          const caption = table.caption?.textContent.trim();
          const heading = table.closest("section")?.querySelector("h2, h3")?.textContent.trim();
          table.setAttribute("aria-label", caption || heading || "Scrollable table");
          table.dataset.ksResponsiveTableLabel = "true";
        }
      } else {
        if (table.dataset.ksResponsiveTableTabindex) {
          table.removeAttribute("tabindex");
          delete table.dataset.ksResponsiveTableTabindex;
        }
        if (table.dataset.ksResponsiveTableLabel) {
          table.removeAttribute("aria-label");
          delete table.dataset.ksResponsiveTableLabel;
        }
      }
    });
  };
  updateScrollableTables();
  responsiveTableViewport.addEventListener("change", updateScrollableTables);

  const toggle = document.querySelector("[data-ks-sidebar-toggle]");
  const sidebar = document.getElementById("ks-sidebar");
  if (!toggle || !sidebar) return;

  const mobileSidebar = window.matchMedia("(max-width: 991.98px)");
  const compactWidth = window.matchMedia("(min-width: 992px) and (max-width: 1199.98px)");
  const updateToggleState = () => {
    const expanded = mobileSidebar.matches
      ? sidebar.classList.contains("show")
      : !document.body.classList.contains("ks-sidebar-collapsed");
    toggle.setAttribute("aria-expanded", String(expanded));
  };
  try {
    const preference = window.localStorage.getItem("ks-sidebar-collapsed");
    if (preference === "true") document.body.classList.add("ks-sidebar-collapsed");
    if (preference === "false") document.body.classList.add("ks-sidebar-expanded");
  } catch (error) {
    console.warn("Sidebar preference could not be read; using the default layout.", error);
  }

  toggle.addEventListener("click", () => {
    if (mobileSidebar.matches) {
      const instance = window.bootstrap?.Offcanvas.getOrCreateInstance(sidebar);
      if (instance) instance.toggle();
      return;
    }

    document.body.classList.toggle("ks-sidebar-collapsed");
    document.body.classList.toggle("ks-sidebar-expanded", !document.body.classList.contains("ks-sidebar-collapsed"));
    updateToggleState();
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
  updateToggleState();
  sidebar.addEventListener("shown.bs.offcanvas", updateToggleState);
  sidebar.addEventListener("hidden.bs.offcanvas", updateToggleState);
  window.addEventListener("resize", updateToggleState);
  compactWidth.addEventListener("change", (event) => {
    if (event.matches && !document.body.classList.contains("ks-sidebar-expanded")) {
      document.body.classList.add("ks-sidebar-collapsed");
    }
    updateToggleState();
  });
})();
