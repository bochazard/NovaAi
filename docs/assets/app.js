(() => {
  const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  // 1. Mobile navigation toggle & outside click dismissal
  const navToggle = document.querySelector("[data-nav-toggle]");
  const navLinks = document.querySelector("[data-nav-links]");
  if (navToggle && navLinks) {
    navToggle.addEventListener("click", (e) => {
      e.stopPropagation();
      const isOpen = navLinks.classList.toggle("open");
      navToggle.setAttribute("aria-expanded", String(isOpen));
    });
    navLinks.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", () => {
        navLinks.classList.remove("open");
        navToggle.setAttribute("aria-expanded", "false");
      });
    });
    document.addEventListener("click", (e) => {
      if (navLinks.classList.contains("open") && !navLinks.contains(e.target) && !navToggle.contains(e.target)) {
        navLinks.classList.remove("open");
        navToggle.setAttribute("aria-expanded", "false");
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
        { threshold: 0.12, rootMargin: "0px 0px -32px 0px" }
      );
      revealItems.forEach((el, idx) => {
        el.style.transitionDelay = `${Math.min(idx % 6, 4) * 70}ms`;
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
      previewTabs.forEach((t) => t.classList.toggle("active", t === btn));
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
      legalTabs.forEach((t) => t.classList.toggle("active", t === btn));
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

  if (apkButtons.length > 0) {
    fetch("https://api.github.com/repos/bochazard/NovaAi/releases/latest", {
      headers: { Accept: "application/vnd.github+json" },
    })
      .then((res) => (res.ok ? res.json() : null))
      .then((release) => {
        if (!release) return;
        const assets = Array.isArray(release.assets) ? release.assets : [];
        const apkAsset = assets.find((a) => String(a.name || "").toLowerCase().endsWith(".apk"));
        const downloadUrl = apkAsset?.browser_download_url || "https://github.com/bochazard/NovaAi/releases/latest/download/NOVA-AI.apk";
        const tag = release.tag_name || "v1.2.1";

        if (downloadUrl) {
          apkButtons.forEach((btn) => {
            btn.setAttribute("href", downloadUrl);
          });
        }
        if (versionEl) versionEl.textContent = tag;
        if (heroBadgeEl) heroBadgeEl.textContent = `${tag} • Android APK Ready`;
        if (sizeEl && apkAsset?.size) {
          const mb = (apkAsset.size / (1024 * 1024)).toFixed(1);
          sizeEl.textContent = `${mb} MB`;
        }
        if (dateEl && release.published_at) {
          const published = new Date(release.published_at);
          dateEl.textContent = published.toLocaleDateString(undefined, {
            month: "short",
            day: "numeric",
            year: "numeric",
          });
        }
      .catch(() => {
        apkButtons.forEach((btn) => {
          btn.setAttribute("href", "https://github.com/bochazard/NovaAi/releases/latest/download/NOVA-AI.apk");
        });
      });
  }

  // 6. Subtle animated constellation canvas background
  const canvas = document.getElementById("nova-canvas");
  if (canvas && !prefersReducedMotion) {
    const ctx = canvas.getContext("2d");
    if (ctx) {
      let width = 0;
      let height = 0;
      const particles = [];
      const count = window.innerWidth < 720 ? 28 : 54;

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
          vx: (Math.random() - 0.5) * 0.35,
          vy: (Math.random() - 0.5) * 0.35,
          r: Math.random() * 1.8 + 0.8,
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
          ctx.fillStyle = p.cyan ? "rgba(69, 224, 214, 0.55)" : "rgba(155, 123, 255, 0.55)";
          ctx.fill();

          for (let j = i + 1; j < particles.length; j++) {
            const q = particles[j];
            const dx = p.x - q.x;
            const dy = p.y - q.y;
            const dist = Math.hypot(dx, dy);
            if (dist < 130) {
              ctx.beginPath();
              ctx.moveTo(p.x, p.y);
              ctx.lineTo(q.x, q.y);
              ctx.strokeStyle = `rgba(155, 123, 255, ${(1 - dist / 130) * 0.14})`;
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

  // 7. Roblox OAuth 2.0 Web Callback Bridge
  const urlParams = new URLSearchParams(window.location.search);
  const oauthCode = urlParams.get("code");
  const oauthError = urlParams.get("error");
  if (oauthCode || oauthError) {
    const appRedirect = "novaai://oauth/roblox" + window.location.search;
    const banner = document.createElement("div");
    banner.style.position = "fixed";
    banner.style.top = "18px";
    banner.style.left = "50%";
    banner.style.transform = "translateX(-50%)";
    banner.style.zIndex = "9999";
    banner.style.background = "#141a2b";
    banner.style.border = "1px solid #9b7bff";
    banner.style.padding = "16px 24px";
    banner.style.borderRadius = "16px";
    banner.style.boxShadow = "0 20px 60px rgba(0,0,0,0.8)";
    banner.style.textAlign = "center";
    banner.style.maxWidth = "90vw";
    banner.innerHTML = `
      <div style="font-weight:700;color:#c8b2ff;margin-bottom:6px;">✦ Roblox Authorization Received</div>
      <div style="font-size:0.86rem;color:#9da8c4;margin-bottom:12px;">Returning to NOVA AI Android app...</div>
      <a href="${appRedirect}" style="display:inline-block;background:#9b7bff;color:#fff;font-weight:700;padding:8px 18px;border-radius:99px;font-size:0.88rem;">Open App</a>
    `;
    document.body.appendChild(banner);
    setTimeout(() => {
      window.location.href = appRedirect;
    }, 400);
  }
})();
