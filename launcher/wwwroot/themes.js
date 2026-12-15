"use strict";
const STUDIO_THEMES = [
  {
    "id": "dark",
    "name": "Тёмная",
    "bg": "#10141e",
    "card": "#1a2130",
    "accent": "#86a9ff"
  },
  {
    "id": "midnight",
    "name": "Полночь",
    "bg": "#0d1629",
    "card": "#15243e",
    "accent": "#87b5ff"
  },
  {
    "id": "oled",
    "name": "OLED",
    "bg": "#000000",
    "card": "#111215",
    "accent": "#b8c5ff"
  },
  {
    "id": "graphite",
    "name": "Графит",
    "bg": "#1b1d22",
    "card": "#262a32",
    "accent": "#b6c3db"
  },
  {
    "id": "amethyst",
    "name": "Аметист",
    "bg": "#1b1429",
    "card": "#2a203c",
    "accent": "#c5a0ff"
  },
  {
    "id": "glass",
    "name": "Стекло",
    "bg": "#111c2b",
    "card": "#203149",
    "accent": "#9bdcff"
  },
  {
    "id": "aero",
    "name": "Frutiger Aero",
    "bg": "#103a55",
    "card": "#174d6b",
    "accent": "#1fa6f2"
  },
  {
    "id": "dreamcore",
    "name": "Dreamcore",
    "bg": "#dce8ff",
    "card": "#f7f1fb",
    "accent": "#7fa8ff"
  },
  {
    "id": "weirdcore",
    "name": "Weirdcore",
    "bg": "#222620",
    "card": "#383c33",
    "accent": "#d66a66"
  },
  {
    "id": "mcweird",
    "name": "Minecraft Weirdcore",
    "bg": "#1b251b",
    "card": "#29372a",
    "accent": "#83b760"
  },
  {
    "id": "newyear",
    "name": "Новогодняя",
    "bg": "#102a24",
    "card": "#1c3a32",
    "accent": "#d3545e"
  },
  {
    "id": "aurora",
    "name": "Aurora",
    "bg": "#0c2528",
    "card": "#16383d",
    "accent": "#75e4c4"
  },
  {
    "id": "sakura",
    "name": "Sakura",
    "bg": "#291b28",
    "card": "#3b2939",
    "accent": "#f5a7ce"
  },
  {
    "id": "dune",
    "name": "Dune",
    "bg": "#28221b",
    "card": "#393024",
    "accent": "#e8bd7e"
  },
  {
    "id": "glacier",
    "name": "Glacier",
    "bg": "#13212e",
    "card": "#1f3344",
    "accent": "#96d9f0"
  }
];
const LEGACY_THEME_IDS = ["dark", "glass", "midnight", "oled", "aero", "dreamcore", "weirdcore", "mcweird", "newyear"];
const LEGACY_ACCENTS = {aero:"#1FA6F2", dreamcore:"#7FA8FF", weirdcore:"#B83232", mcweird:"#5C963C", newyear:"#D62D3A"};
const SWAPPED_THEMES = new Set(["aero", "dreamcore", "weirdcore", "mcweird", "newyear"]);
const usesLegacyArtwork = (id, legacyCollection) => legacyCollection !== SWAPPED_THEMES.has(id);
const LEGACY_WALLS = [["space", "Космос"], ["sunset", "Закат"], ["aurora", "Сияние"], ["stars", "Звездопад"], ["nebula", "Туманность"],
  ["aero", "Frutiger Aero"], ["dreamcore", "Dreamcore"], ["weirdcore", "Weirdcore"], ["mcweird", "Minecraft Weirdcore"], ["newyear", "Новогодний"]];
