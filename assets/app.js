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

  // 8. AI Song Studio & Web Audio Multi-Voice Synthesizer
  const songTitleEl = document.getElementById("song-title-display");
  const songMetaEl = document.getElementById("song-meta-display");
  const songPresetSelect = document.getElementById("song-preset-select");
  const songVisualizer = document.getElementById("song-visualizer");
  const visualizerOverlay = document.getElementById("visualizer-overlay-text");
  const btnSongPlay = document.getElementById("btn-song-play");
  const btnSongPlayText = document.getElementById("btn-song-play-text");
  const btnSongStop = document.getElementById("btn-song-stop");
  const songProgressBar = document.getElementById("song-progress-bar");
  const songProgressFill = document.getElementById("song-progress-fill");
  const songTimeCurrent = document.getElementById("song-time-current");
  const songTimeTotal = document.getElementById("song-time-total");
  const songTempoRange = document.getElementById("song-tempo-range");
  const songTempoVal = document.getElementById("song-tempo-val");
  const songChordsList = document.getElementById("song-chords-list");
  const webSongLyrics = document.getElementById("web-song-lyrics");
  const songJsonDrawer = document.getElementById("song-json-drawer");
  const songJsonInput = document.getElementById("song-json-input");
  const btnToggleJson = document.getElementById("btn-toggle-json");
  const btnLoadJson = document.getElementById("btn-load-json");
  const btnCopyPreviewLink = document.getElementById("btn-copy-preview-link");
  const copyLinkFeedback = document.getElementById("copy-link-feedback");

  if (btnSongPlay && songVisualizer) {
    const PRESET_SONGS = {
      synthwave: {
        title: "Neon Horizon",
        genre: "Synthwave",
        mood: "Euphoric & Driving",
        key: "C Major",
        bpm: 120,
        chords: ["Am", "F", "C", "G"],
        notes: [
          { note: "A", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.9 },
          { note: "C", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.85 },
          { note: "E", octave: 5, durationSeconds: 0.75, voice: "melody", velocity: 0.9 },
          { note: "D", octave: 5, durationSeconds: 0.25, voice: "melody", velocity: 0.8 },
          { note: "C", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.85 },
          { note: "A", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.8 },
          { note: "F", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.9 },
          { note: "G", octave: 4, durationSeconds: 0.5, voice: "melody", velocity: 0.85 },
          { note: "E", octave: 4, durationSeconds: 1.0, voice: "melody", velocity: 0.9 },
          { note: "A", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 },
          { note: "F", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 },
          { note: "C", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 },
          { note: "G", octave: 2, durationSeconds: 1.0, voice: "bass", velocity: 0.85 }
        ],
        lyrics: "[Verse 1]\nWalking through the neon rain\nCity circuits pulsing bright\nNova guiding through the night\n\n[Chorus]\nNeon horizon call my name\nBinary stars ignite the flame"
      },
      aurora: {
        title: "Aurora Dreams",
        genre: "Lofi Ambient",
        mood: "Chill & Dreamy",
        key: "F Major",
        bpm: 84,
        chords: ["Dm", "Bb", "F", "C"],
        notes: [
          { note: "F", octave: 4, durationSeconds: 0.7, voice: "melody", velocity: 0.7 },
          { note: "A", octave: 4, durationSeconds: 0.7, voice: "melody", velocity: 0.75 },
          { note: "C", octave: 5, durationSeconds: 1.0, voice: "melody", velocity: 0.8 },
          { note: "Bb", octave: 4, durationSeconds: 0.7, voice: "melody", velocity: 0.7 },
          { note: "G", octave: 4, durationSeconds: 0.7, voice: "melody", velocity: 0.7 },
          { note: "F", octave: 4, durationSeconds: 1.2, voice: "melody", velocity: 0.75 }
        ],
        lyrics: "[Intro]\nSoft lavender glow\nDrifting above the snow\n\n[Outro]\nEchoes of starlight"
      },
      cyber: {
        title: "Cyber Ascent",
        genre: "Cyberpunk Electro",
        mood: "Dark & Intense",
        key: "D Minor",
        bpm: 135,
        chords: ["Dm", "Bb", "C", "A"],
        notes: [
          { note: "D", octave: 4, durationSeconds: 0.35, voice: "melody", velocity: 0.95 },
          { note: "F", octave: 4, durationSeconds: 0.35, voice: "melody", velocity: 0.9 },
          { note: "A", octave: 4, durationSeconds: 0.35, voice: "melody", velocity: 0.95 },
          { note: "D", octave: 5, durationSeconds: 0.7, voice: "melody", velocity: 1.0 },
          { note: "C", octave: 5, durationSeconds: 0.35, voice: "melody", velocity: 0.9 },
          { note: "A#", octave: 4, durationSeconds: 0.35, voice: "melody", velocity: 0.9 }
        ],
        lyrics: "[Hook]\nGrid overload\nOverride the mainframe\nAscent begins now"
      },
      roblox: {
        title: "Roblox Obby Jam",
        genre: "8-bit Chiptune",
        mood: "Playful & Fast",
        key: "G Major",
        bpm: 140,
        chords: ["G", "Em", "C", "D"],
        notes: [
          { note: "G", octave: 4, durationSeconds: 0.25, voice: "melody", velocity: 0.85 },
          { note: "B", octave: 4, durationSeconds: 0.25, voice: "melody", velocity: 0.85 },
          { note: "D", octave: 5, durationSeconds: 0.25, voice: "melody", velocity: 0.9 },
          { note: "G", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.95 },
          { note: "E", octave: 5, durationSeconds: 0.25, voice: "melody", velocity: 0.85 },
          { note: "D", octave: 5, durationSeconds: 0.5, voice: "melody", velocity: 0.85 }
        ],
        lyrics: "[Stage 1]\nJump the laser beams\nSpeed run through the obby\nReach the golden crown!"
      }
    };

    let activeSong = PRESET_SONGS.synthwave;
    let audioCtx = null;
    let masterGain = null;
    let analyser = null;
    let activeNodes = [];
    let isPlaying = false;
    let playbackStartTime = 0;
    let songDuration = 16.0;
    let animFrameId = null;

    const NOTE_SEMITONES = {
      C: 0, "C#": 1, DB: 1, D: 2, "D#": 3, EB: 3, E: 4,
      F: 5, "F#": 6, GB: 6, G: 7, "G#": 8, AB: 8, A: 9, "A#": 10, BB: 10, B: 11
    };

    const getNoteFreq = (noteName, octave = 4) => {
      const clean = String(noteName || "C").trim().toUpperCase();
      const semitone = NOTE_SEMITONES[clean] ?? 0;
      const semitonesFromA4 = (semitone - 9) + (octave - 4) * 12;
      return 440 * Math.pow(2, semitonesFromA4 / 12);
    };

    const CHORD_INTERVALS = {
      AM: [getNoteFreq("A", 3), getNoteFreq("C", 4), getNoteFreq("E", 4)],
      F: [getNoteFreq("F", 3), getNoteFreq("A", 3), getNoteFreq("C", 4)],
      C: [getNoteFreq("C", 3), getNoteFreq("E", 3), getNoteFreq("G", 3)],
      G: [getNoteFreq("G", 3), getNoteFreq("B", 3), getNoteFreq("D", 4)],
      DM: [getNoteFreq("D", 3), getNoteFreq("F", 3), getNoteFreq("A", 3)],
      BB: [getNoteFreq("A#", 3), getNoteFreq("D", 4), getNoteFreq("F", 4)],
      EM: [getNoteFreq("E", 3), getNoteFreq("G", 3), getNoteFreq("B", 3)],
      D: [getNoteFreq("D", 3), getNoteFreq("F#", 3), getNoteFreq("A", 3)],
      A: [getNoteFreq("A", 3), getNoteFreq("C#", 4), getNoteFreq("E", 4)],
      E: [getNoteFreq("E", 3), getNoteFreq("G#", 3), getNoteFreq("B", 3)],
      BM: [getNoteFreq("B", 3), getNoteFreq("D", 4), getNoteFreq("F#", 4)]
    };

    const updateSongUI = () => {
      if (songTitleEl) songTitleEl.textContent = activeSong.title || "Untitled Track";
      if (songMetaEl) {
        songMetaEl.textContent = `${activeSong.genre || "Electronic"} • ${activeSong.bpm || 120} BPM • Key of ${activeSong.key || "C"}`;
      }
      if (songTempoRange) songTempoRange.value = activeSong.bpm || 120;
      if (songTempoVal) songTempoVal.textContent = activeSong.bpm || 120;

      if (songChordsList) {
        songChordsList.innerHTML = "";
        const chords = Array.isArray(activeSong.chords) ? activeSong.chords : ["Am", "F", "C", "G"];
        chords.forEach((ch) => {
          const pill = document.createElement("span");
          pill.className = "chord-pill";
          pill.textContent = ch;
          songChordsList.appendChild(pill);
        });
      }

      if (webSongLyrics) {
        webSongLyrics.textContent = activeSong.lyrics || "(Instrumental Track)";
      }

      if (songJsonInput) {
        songJsonInput.value = JSON.stringify(activeSong, null, 2);
      }

      calculateTotalDuration();
      if (songTimeTotal) {
        const mins = Math.floor(songDuration / 60);
        const secs = Math.floor(songDuration % 60).toString().padStart(2, "0");
        songTimeTotal.textContent = `${mins}:${secs}`;
      }
      if (songTimeCurrent) songTimeCurrent.textContent = "0:00";
      if (songProgressFill) songProgressFill.style.width = "0%";
    };

    const calculateTotalDuration = () => {
      let dur = 0;
      if (Array.isArray(activeSong.notes)) {
        dur = activeSong.notes.reduce((acc, n) => acc + (Number(n.durationSeconds) || 0.4), 0);
      }
      songDuration = Math.max(dur, 12.0);
    };

    const stopPlayback = () => {
      if (!isPlaying) return;
      isPlaying = false;
      activeNodes.forEach((node) => {
        try {
          if (node.stop) node.stop();
          if (node.disconnect) node.disconnect();
        } catch (_) {}
      });
      activeNodes = [];

      if (btnSongPlayText) btnSongPlayText.textContent = "Play Track";
      if (visualizerOverlay) visualizerOverlay.style.display = "flex";
      if (animFrameId) cancelAnimationFrame(animFrameId);
      drawStaticVisualizer();
      if (songProgressFill) songProgressFill.style.width = "0%";
      if (songTimeCurrent) songTimeCurrent.textContent = "0:00";
    };

    const playSong = () => {
      if (isPlaying) {
        stopPlayback();
        return;
      }

      const AudioContextClass = window.AudioContext || window.webkitAudioContext;
      if (!AudioContextClass) {
        alert("Web Audio API is not supported in this browser.");
        return;
      }

      if (!audioCtx) {
        audioCtx = new AudioContextClass();
      } else if (audioCtx.state === "suspended") {
        audioCtx.resume();
      }

      masterGain = audioCtx.createGain();
      masterGain.gain.setValueAtTime(0.7, audioCtx.currentTime);

      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 64;
      analyser.smoothingTimeConstant = 0.75;

      masterGain.connect(analyser);
      analyser.connect(audioCtx.destination);

      const tempo = Number(songTempoRange?.value || activeSong.bpm || 120);
      const tempoScale = 120 / Math.max(tempo, 60);
      calculateTotalDuration();
      const effectiveDuration = songDuration * tempoScale;

      const now = audioCtx.currentTime + 0.05;
      playbackStartTime = now;
      isPlaying = true;
      if (btnSongPlayText) btnSongPlayText.textContent = "Pause / Stop";
      if (visualizerOverlay) visualizerOverlay.style.display = "none";

      // 1. Synthesize Chord Bed
      const chords = Array.isArray(activeSong.chords) && activeSong.chords.length > 0
        ? activeSong.chords
        : ["Am", "F", "C", "G"];
      const chordDuration = (effectiveDuration / chords.length);

      chords.forEach((chordName, idx) => {
        const chordStart = now + (idx * chordDuration);
        const freqs = CHORD_INTERVALS[chordName.toUpperCase()] || [220, 261.63, 329.63];

        freqs.forEach((freq) => {
          const osc = audioCtx.createOscillator();
          const chordGain = audioCtx.createGain();
          const filter = audioCtx.createBiquadFilter();

          osc.type = "sawtooth";
          osc.frequency.setValueAtTime(freq, chordStart);

          filter.type = "lowpass";
          filter.frequency.setValueAtTime(900, chordStart);

          chordGain.gain.setValueAtTime(0.001, chordStart);
          chordGain.gain.linearRampToValueAtTime(0.08, chordStart + 0.15);
          chordGain.gain.setValueAtTime(0.08, chordStart + chordDuration - 0.1);
          chordGain.gain.exponentialRampToValueAtTime(0.001, chordStart + chordDuration);

          osc.connect(filter);
          filter.connect(chordGain);
          chordGain.connect(masterGain);

          osc.start(chordStart);
          osc.stop(chordStart + chordDuration);
          activeNodes.push(osc);
        });
      });

      // 2. Synthesize Lead Melody Notes
      let noteCursor = now;
      const notes = Array.isArray(activeSong.notes) && activeSong.notes.length > 0
        ? activeSong.notes
        : [
            { note: "C", octave: 4, durationSeconds: 0.5 },
            { note: "E", octave: 4, durationSeconds: 0.5 },
            { note: "G", octave: 4, durationSeconds: 0.5 },
            { note: "C", octave: 5, durationSeconds: 1.0 }
          ];

      notes.forEach((noteItem) => {
        const rawDur = Number(noteItem.durationSeconds) || 0.4;
        const noteDur = rawDur * tempoScale;
        const noteFreq = getNoteFreq(noteItem.note, noteItem.octave || 4);
        const velocity = Math.min(Math.max(Number(noteItem.velocity) || 0.8, 0.2), 1.0);
        const voice = String(noteItem.voice || "melody").toLowerCase();

        const osc = audioCtx.createOscillator();
        const noteGain = audioCtx.createGain();

        if (voice === "bass") {
          osc.type = "triangle";
          noteGain.gain.setValueAtTime(0.001, noteCursor);
          noteGain.gain.linearRampToValueAtTime(0.2 * velocity, noteCursor + 0.05);
          noteGain.gain.exponentialRampToValueAtTime(0.001, noteCursor + noteDur);
        } else {
          osc.type = "sine";
          noteGain.gain.setValueAtTime(0.001, noteCursor);
          noteGain.gain.linearRampToValueAtTime(0.18 * velocity, noteCursor + 0.04);
          noteGain.gain.setValueAtTime(0.14 * velocity, noteCursor + noteDur * 0.7);
          noteGain.gain.exponentialRampToValueAtTime(0.001, noteCursor + noteDur);
        }

        osc.frequency.setValueAtTime(noteFreq, noteCursor);
        osc.connect(noteGain);
        noteGain.connect(masterGain);

        osc.start(noteCursor);
        osc.stop(noteCursor + noteDur);
        activeNodes.push(osc);

        noteCursor += noteDur;
      });

      // 3. Rhythm Clicks / Drum Bursts on beats
      const beatInterval = (60 / Math.max(tempo, 60));
      const totalBeats = Math.floor(effectiveDuration / beatInterval);

      for (let b = 0; b < totalBeats; b++) {
        const beatTime = now + (b * beatInterval);
        const clickOsc = audioCtx.createOscillator();
        const clickGain = audioCtx.createGain();

        clickOsc.type = "sine";
        clickOsc.frequency.setValueAtTime(b % 2 === 0 ? 140 : 80, beatTime);
        clickOsc.frequency.exponentialRampToValueAtTime(30, beatTime + 0.06);

        clickGain.gain.setValueAtTime(0.12, beatTime);
        clickGain.gain.exponentialRampToValueAtTime(0.001, beatTime + 0.06);

        clickOsc.connect(clickGain);
        clickGain.connect(masterGain);

        clickOsc.start(beatTime);
        clickOsc.stop(beatTime + 0.07);
        activeNodes.push(clickOsc);
      }

      // Schedule auto-stop when song completes
      setTimeout(() => {
        if (isPlaying) stopPlayback();
      }, (effectiveDuration + 0.2) * 1000);

      // Start visualizer loop & scrubber tracker
      startVisualizerLoop(effectiveDuration);
    };

    const drawStaticVisualizer = () => {
      const canvas = songVisualizer;
      const ctx = canvas.getContext("2d");
      if (!ctx) return;
      canvas.width = canvas.clientWidth || 300;
      canvas.height = canvas.clientHeight || 90;

      ctx.clearRect(0, 0, canvas.width, canvas.height);
      const barCount = 32;
      const barWidth = canvas.width / barCount;

      for (let i = 0; i < barCount; i++) {
        const h = 4 + Math.sin(i * 0.4) * 3;
        ctx.fillStyle = "rgba(147, 51, 234, 0.25)";
        ctx.fillRect(i * barWidth + 2, canvas.height - h - 4, barWidth - 4, h);
      }
    };

    const startVisualizerLoop = (totalDur) => {
      const canvas = songVisualizer;
      const ctx = canvas.getContext("2d");
      if (!ctx || !analyser) return;

      const bufferLength = analyser.frequencyBinCount;
      const dataArray = new Uint8Array(bufferLength);

      const render = () => {
        if (!isPlaying) return;

        canvas.width = canvas.clientWidth || 300;
        canvas.height = canvas.clientHeight || 90;

        analyser.getByteFrequencyData(dataArray);

        ctx.clearRect(0, 0, canvas.width, canvas.height);

        const barCount = 32;
        const barWidth = canvas.width / barCount;

        for (let i = 0; i < barCount; i++) {
          const val = dataArray[i % bufferLength] || 0;
          const pct = val / 255;
          const h = Math.max(pct * (canvas.height - 12), 4);

          const grad = ctx.createLinearGradient(0, canvas.height - h, 0, canvas.height);
          grad.addColorStop(0, "#45e0d6");
          grad.addColorStop(1, "#9333ea");

          ctx.fillStyle = grad;
          ctx.beginPath();
          ctx.roundRect(i * barWidth + 2, canvas.height - h - 4, barWidth - 4, h, [4, 4, 0, 0]);
          ctx.fill();
        }

        // Update scrubber & elapsed time
        if (audioCtx) {
          const elapsed = Math.max(audioCtx.currentTime - playbackStartTime, 0);
          const progress = Math.min((elapsed / totalDur) * 100, 100);
          if (songProgressFill) songProgressFill.style.width = `${progress}%`;
          if (songProgressBar) songProgressBar.setAttribute("aria-valuenow", String(Math.round(progress)));
          if (songTimeCurrent) {
            const m = Math.floor(elapsed / 60);
            const s = Math.floor(elapsed % 60).toString().padStart(2, "0");
            songTimeCurrent.textContent = `${m}:${s}`;
          }
        }

        animFrameId = requestAnimationFrame(render);
      };

      animFrameId = requestAnimationFrame(render);
    };

    // Deep-link URL hash parser: #song=<base64url>
    const checkSongDeepLink = () => {
      const hash = window.location.hash || "";
      if (hash.startsWith("#song=")) {
        try {
          const rawBase64 = hash.replace("#song=", "").trim();
          let b64 = rawBase64.replace(/-/g, "+").replace(/_/g, "/");
          while (b64.length % 4 !== 0) b64 += "=";
          const jsonStr = decodeURIComponent(escape(atob(b64)));
          const parsed = JSON.parse(jsonStr);

          if (parsed && typeof parsed.title === "string") {
            activeSong = parsed;
            updateSongUI();

            const songsSection = document.getElementById("songs");
            if (songsSection) {
              songsSection.scrollIntoView({ behavior: "smooth" });
            }
          }
        } catch (e) {
          console.warn("Could not parse #song hash:", e);
        }
      }
    };

    // Event Listeners
    btnSongPlay.addEventListener("click", playSong);
    btnSongStop.addEventListener("click", stopPlayback);

    if (songPresetSelect) {
      songPresetSelect.addEventListener("change", (e) => {
        const val = e.target.value;
        if (PRESET_SONGS[val]) {
          stopPlayback();
          activeSong = PRESET_SONGS[val];
          updateSongUI();
        }
      });
    }

    if (songTempoRange) {
      songTempoRange.addEventListener("input", (e) => {
        if (songTempoVal) songTempoVal.textContent = e.target.value;
      });
    }

    if (btnToggleJson && songJsonDrawer) {
      btnToggleJson.addEventListener("click", () => {
        const isHidden = songJsonDrawer.style.display === "none";
        songJsonDrawer.style.display = isHidden ? "block" : "none";
        if (isHidden && songJsonInput) {
          songJsonInput.value = JSON.stringify(activeSong, null, 2);
        }
      });
    }

    if (btnLoadJson && songJsonInput) {
      btnLoadJson.addEventListener("click", () => {
        try {
          const custom = JSON.parse(songJsonInput.value);
          if (custom && typeof custom.title === "string") {
            stopPlayback();
            activeSong = custom;
            updateSongUI();
            alert(`Loaded track "${custom.title}" successfully!`);
          } else {
            alert("Invalid NovaSongSpec JSON: missing title property.");
          }
        } catch (err) {
          alert(`JSON parse error: ${err.message}`);
        }
      });
    }

    if (btnCopyPreviewLink) {
      btnCopyPreviewLink.addEventListener("click", () => {
        try {
          const jsonStr = JSON.stringify(activeSong);
          const b64 = btoa(unescape(encodeURIComponent(jsonStr)))
            .replace(/\+/g, "-")
            .replace(/\//g, "_")
            .replace(/=+$/, "");
          const previewUrl = `${window.location.origin}${window.location.pathname}#song=${b64}`;

          if (navigator.clipboard && navigator.clipboard.writeText) {
            navigator.clipboard.writeText(previewUrl).then(() => {
              if (copyLinkFeedback) {
                copyLinkFeedback.style.display = "inline";
                setTimeout(() => { copyLinkFeedback.style.display = "none"; }, 2500);
              }
            });
          } else {
            prompt("Copy this preview link:", previewUrl);
          }
        } catch (err) {
          alert(`Could not generate preview link: ${err.message}`);
        }
      });
    }

    // Scrubber click seeking
    if (songProgressBar) {
      songProgressBar.addEventListener("click", (e) => {
        const rect = songProgressBar.getBoundingClientRect();
        const clickX = e.clientX - rect.left;
        const pct = Math.min(Math.max(clickX / rect.width, 0), 1);
        if (songProgressFill) songProgressFill.style.width = `${pct * 100}%`;
      });
    }

    window.addEventListener("hashchange", checkSongDeepLink);
    window.addEventListener("resize", drawStaticVisualizer);

    // Initial setup
    updateSongUI();
    drawStaticVisualizer();
    checkSongDeepLink();
  }
})();

