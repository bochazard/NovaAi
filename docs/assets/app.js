(() => {
  const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  // 1. Mobile navigation drawer toggle, outside-click & Escape key dismissal
  const navToggle = document.querySelector("[data-nav-toggle]");
  const navLinks = document.querySelector("[data-nav-links]");
  if (navToggle && navLinks) {
    const closeNav = () => {
      navLinks.classList.remove("open");
      navToggle.setAttribute("aria-expanded", "false");
    };

    navToggle.addEventListener("click", (e) => {
      e.stopPropagation();
      const isOpen = navLinks.classList.toggle("open");
      navToggle.setAttribute("aria-expanded", String(isOpen));
    });

    navLinks.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", closeNav);
    });

    document.addEventListener("click", (e) => {
      if (navLinks.classList.contains("open") && !navLinks.contains(e.target) && !navToggle.contains(e.target)) {
        closeNav();
      }
    });

    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && navLinks.classList.contains("open")) {
        closeNav();
      }
    });

    window.addEventListener("resize", () => {
      if (window.innerWidth > 720 && navLinks.classList.contains("open")) {
        closeNav();
      }
    });
  }

  // 2. Scroll reveal observer
  const revealItems = document.querySelectorAll("[data-reveal]");
  if (revealItems.length > 0) {
    if (prefersReducedMotion || !("IntersectionObserver" in window)) {
      revealItems.forEach((el) => el.classList.add("is-visible"));
    } else {
      const observer = new IntersectionObserver(
        (entries) => {
          entries.forEach((entry) => {
            if (entry.isIntersecting) {
              entry.target.classList.add("is-visible");
              observer.unobserve(entry.target);
            }
          });
        },
        { threshold: 0.08, rootMargin: "0px 0px -24px 0px" }
      );
      revealItems.forEach((el, idx) => {
        el.style.transitionDelay = `${Math.min(idx % 6, 4) * 65}ms`;
        observer.observe(el);
      });
    }
  }

  // 3. Interactive phone interface tabs
  const previewTabs = document.querySelectorAll("[data-preview-tab]");
  const previewPanels = document.querySelectorAll("[data-preview-panel]");
  previewTabs.forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.getAttribute("data-preview-tab");
      previewTabs.forEach((t) => {
        const isActive = t === btn;
        t.classList.toggle("active", isActive);
        t.setAttribute("aria-selected", String(isActive));
      });
      previewPanels.forEach((p) =>
        p.classList.toggle("active", p.getAttribute("data-preview-panel") === target)
      );
    });
  });

  // 4. In-page legal tabs (Privacy Policy / Terms of Service)
  const legalTabs = document.querySelectorAll("[data-legal-tab]");
  const legalPanels = document.querySelectorAll("[data-legal-panel]");
  legalTabs.forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.getAttribute("data-legal-tab");
      legalTabs.forEach((t) => {
        const isActive = t === btn;
        t.classList.toggle("active", isActive);
        t.setAttribute("aria-selected", String(isActive));
      });
      legalPanels.forEach((p) =>
        p.classList.toggle("active", p.getAttribute("data-legal-panel") === target)
      );
    });
  });

  // 5. Fetch latest NOVA-AI.apk metadata from GitHub Releases
  const apkButtons = document.querySelectorAll(".apk-download-btn");
  const versionEl = document.getElementById("release-version");
  const sizeEl = document.getElementById("release-size");
  const dateEl = document.getElementById("release-date");
  const heroBadgeEl = document.getElementById("hero-version-badge");
  const fallbackApkUrl = "https://github.com/bochazard/NovaAi/releases/latest/download/NOVA-AI.apk";

  if (apkButtons.length > 0) {
    fetch("https://api.github.com/repos/bochazard/NovaAi/releases/latest", {
      headers: { Accept: "application/vnd.github+json" },
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((release) => {
        if (!release) return;
        const assets = Array.isArray(release.assets) ? release.assets : [];
        const apkAsset = assets.find((a) => String(a.name || "").toLowerCase().endsWith(".apk"));
        const rawDownloadUrl = apkAsset?.browser_download_url || fallbackApkUrl;
        const safeDownloadUrl =
          typeof rawDownloadUrl === "string" && rawDownloadUrl.startsWith("https://github.com/")
            ? rawDownloadUrl
            : fallbackApkUrl;
        const tag = String(release.tag_name || "v1.0.0").slice(0, 24);

        apkButtons.forEach((btn) => btn.setAttribute("href", safeDownloadUrl));
        if (versionEl) versionEl.textContent = tag;
        if (heroBadgeEl) heroBadgeEl.textContent = `${tag} • Android APK Ready`;
        if (sizeEl && Number.isFinite(apkAsset?.size)) {
          const mb = (apkAsset.size / (1024 * 1024)).toFixed(1);
          sizeEl.textContent = `${mb} MB`;
        }
        if (dateEl && release.published_at) {
          const published = new Date(release.published_at);
          if (!Number.isNaN(published.getTime())) {
            dateEl.textContent = published.toLocaleDateString(undefined, {
              month: "short",
              day: "numeric",
              year: "numeric",
            });
          }
        }
      })
      .catch(() => {
        apkButtons.forEach((btn) => btn.setAttribute("href", fallbackApkUrl));
      });
  }

  // 6. Subtle animated constellation canvas background (lightweight on mobile)
  const canvas = document.getElementById("nova-canvas");
  if (canvas && !prefersReducedMotion) {
    const ctx = canvas.getContext("2d");
    if (ctx) {
      let width = 0;
      let height = 0;
      const isMobile = window.innerWidth < 720;
      const count = isMobile ? 22 : 52;
      const particles = [];

      const resize = () => {
        width = canvas.width = window.innerWidth;
        height = canvas.height = window.innerHeight;
      };
      resize();
      window.addEventListener("resize", resize);

      for (let i = 0; i < count; i++) {
        particles.push({
          x: Math.random() * width,
          y: Math.random() * height,
          vx: (Math.random() - 0.5) * 0.3,
          vy: (Math.random() - 0.5) * 0.3,
          r: Math.random() * 1.6 + 0.8,
          cyan: i % 3 === 0,
        });
      }

      const tick = () => {
        ctx.clearRect(0, 0, width, height);
        for (let i = 0; i < particles.length; i++) {
          const p = particles[i];
          p.x += p.vx;
          p.y += p.vy;
          if (p.x < 0 || p.x > width) p.vx *= -1;
          if (p.y < 0 || p.y > height) p.vy *= -1;

          ctx.beginPath();
          ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
          ctx.fillStyle = p.cyan ? "rgba(69, 224, 214, 0.5)" : "rgba(155, 123, 255, 0.5)";
          ctx.fill();

          for (let j = i + 1; j < particles.length; j++) {
            const q = particles[j];
            const dist = Math.hypot(p.x - q.x, p.y - q.y);
            if (dist < 120) {
              ctx.beginPath();
              ctx.moveTo(p.x, p.y);
              ctx.lineTo(q.x, q.y);
              ctx.strokeStyle = `rgba(155, 123, 255, ${(1 - dist / 120) * 0.13})`;
              ctx.lineWidth = 1;
              ctx.stroke();
            }
          }
        }
        requestAnimationFrame(tick);
      };
      requestAnimationFrame(tick);
    }
  }

  // 7. Safe Roblox OAuth 2.0 Web Callback Bridge (only forwards allowlisted OAuth params)
  const urlParams = new URLSearchParams(window.location.search);
  const safeKeys = ["code", "state", "error", "error_description"];
  const filtered = new URLSearchParams();
  for (const key of safeKeys) {
    const val = urlParams.get(key);
    if (val) filtered.set(key, val);
  }

  const isCallbackPage = window.location.pathname.endsWith("roblox-callback.html");
  if (!isCallbackPage && (filtered.has("code") || filtered.has("error"))) {
    const appRedirect = `novaai://oauth/roblox?${filtered.toString()}`;
    const banner = document.createElement("div");
    banner.style.position = "fixed";
    banner.style.top = "calc(16px + env(safe-area-inset-top, 0px))";
    banner.style.left = "50%";
    banner.style.transform = "translateX(-50%)";
    banner.style.zIndex = "9999";
    banner.style.background = "#141a2b";
    banner.style.border = "1px solid #9b7bff";
    banner.style.padding = "16px 20px";
    banner.style.borderRadius = "16px";
    banner.style.boxShadow = "0 20px 60px rgba(0,0,0,0.82)";
    banner.style.textAlign = "center";
    banner.style.width = "min(92vw, 380px)";

    const heading = document.createElement("div");
    heading.textContent = "✦ Roblox Authorization Received";
    heading.style.fontWeight = "700";
    heading.style.color = "#c8b2ff";
    heading.style.marginBottom = "6px";

    const sub = document.createElement("div");
    sub.textContent = "Returning to NOVA AI Android app...";
    sub.style.fontSize = "0.86rem";
    sub.style.color = "#a8b3cf";
    sub.style.marginBottom = "12px";

    const link = document.createElement("a");
    link.setAttribute("href", appRedirect);
    link.textContent = "Open App";
    link.style.display = "inline-flex";
    link.style.alignItems = "center";
    link.style.justifyContent = "center";
    link.style.minHeight = "44px";
    link.style.padding = "8px 20px";
    link.style.borderRadius = "999px";
    link.style.background = "#9b7bff";
    link.style.color = "#070910";
    link.style.fontWeight = "700";
    link.style.fontSize = "0.9rem";

    banner.append(heading, sub, link);
    document.body.appendChild(banner);
    setTimeout(() => {
      window.location.href = appRedirect;
    }, 400);
  }
})();
