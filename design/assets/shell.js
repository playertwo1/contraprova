/* Contraprova + Negotiation Arena — Navegação e Tema (sem CDN, sem dependências externas) */
(function () {
  var STORAGE_KEY = "contraprova_theme";

  function getPreferredTheme() {
    try {
      var saved = localStorage.getItem(STORAGE_KEY);
      if (saved === "light" || saved === "dark") return saved;
    } catch (e) {}
    if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
      return "dark";
    }
    return "light";
  }

  function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    var btns = document.querySelectorAll("[data-theme-toggle]");
    for (var i = 0; i < btns.length; i++) {
      btns[i].textContent = theme === "dark" ? "Tema: Escuro (OLED Studio)" : "Tema: Claro (Apple Pro)";
      btns[i].setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
    }
  }

  function toggleTheme() {
    var current = document.documentElement.getAttribute("data-theme") || "light";
    var next = current === "dark" ? "light" : "dark";
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch (e) {}
    applyTheme(next);
  }

  var screens = [
    { id: "01-login.html", label: "01 · Login IA" },
    { id: "02-inicio.html", label: "02 · Início e Hábito" },
    { id: "03-novo-caso.html", label: "03 · Novo Caso e Modo" },
    { id: "04-dossie.html", label: "04 · Dossiê Financeiro" },
    { id: "05-investigacao.html", label: "05 · Investigação" },
    { id: "06-decisao.html", label: "06 · Decisão" },
    { id: "07-contraprova.html", label: "07 · Contraprova IA" },
    { id: "08-resultado.html", label: "08 · Resultado e Rubrica" },
    { id: "09-pontos-cegos.html", label: "09 · Mapa de Pontos Cegos" },
    { id: "10-conversa.html", label: "10 · Modo Conversa (Arena)" },
    { id: "11-conversa-resultado.html", label: "11 · Resultado Conversa" },
    { id: "12-progresso.html", label: "12 · Progresso e Diário" },
    { id: "13-configuracoes.html", label: "13 · Configurações" },
    { id: "14-erros.html", label: "14 · Estados de Erro" },
    { id: "15-claro-escuro.html", label: "15 · Claro × Escuro" }
  ];

  function initProtoBar() {
    var select = document.querySelector("[data-screen-jump]");
    if (select) {
      var path = window.location.pathname.split("/").pop() || "";
      screens.forEach(function (s) {
        var opt = document.createElement("option");
        opt.value = s.id;
        opt.textContent = s.label;
        if (s.id === path) opt.selected = true;
        select.appendChild(opt);
      });
      select.addEventListener("change", function () {
        if (select.value) window.location.href = select.value;
      });
    }

    var btns = document.querySelectorAll("[data-theme-toggle]");
    for (var i = 0; i < btns.length; i++) {
      btns[i].addEventListener("click", toggleTheme);
    }

    // Tabs genéricas com data-tab-group
    var tabGroups = document.querySelectorAll("[data-tab-group]");
    tabGroups.forEach(function (group) {
      var groupName = group.getAttribute("data-tab-group");
      var tabs = group.querySelectorAll("[data-tab-target]");
      tabs.forEach(function (tab) {
        tab.addEventListener("click", function () {
          var targetId = tab.getAttribute("data-tab-target");
          tabs.forEach(function (t) {
            var active = t === tab;
            t.classList.toggle("is-active", active);
            t.setAttribute("aria-selected", active ? "true" : "false");
          });
          var panels = document.querySelectorAll('[data-tab-panel="' + groupName + '"]');
          panels.forEach(function (p) {
            p.classList.toggle("hidden", p.id !== targetId);
          });
        });
      });
    });
  }

  applyTheme(getPreferredTheme());
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () {
      applyTheme(getPreferredTheme());
      initProtoBar();
    });
  } else {
    initProtoBar();
  }
})();
