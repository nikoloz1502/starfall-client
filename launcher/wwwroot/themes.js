"use strict";
const STUDIO_THEMES = [
  {
    "id": "dark",
    "name": "Тёмная",
    "bg": "#070b14",
    "card": "#11192b",
    "accent": "#6ea8ff"
  },
  {
    "id": "midnight",
    "name": "Полночь",
    "bg": "#050c1f",
    "card": "#0e1d3d",
    "accent": "#5cc8ff"
  },
  {
    "id": "oled",
    "name": "OLED",
    "bg": "#000000",
    "card": "#0c0e14",
    "accent": "#7c9cff"
  },
  {
    "id": "graphite",
    "name": "Графит",
    "bg": "#12141a",
    "card": "#1d212a",
    "accent": "#b8c8e0"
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
    "bg": "#cfe0ff",
    "card": "#f4f6ff",
    "accent": "#86a8ff"
  },
  {
    "id": "weirdcore",
    "name": "Weirdcore",
    "bg": "#141916",
    "card": "#212823",
    "accent": "#f27d76"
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
    "bg": "#081c16",
    "card": "#123026",
    "accent": "#ffd97a"
  },
  {
    "id": "aurora",
    "name": "Aurora",
    "bg": "#05161c",
    "card": "#0e2e37",
    "accent": "#4cf2be"
  },
  {
    "id": "sakura",
    "name": "Sakura",
    "bg": "#1a0f1c",
    "card": "#2f1b32",
    "accent": "#ff8fc2"
  },
  {
    "id": "dune",
    "name": "Dune",
    "bg": "#18110b",
    "card": "#2d2116",
    "accent": "#ffb85c"
  },
  {
    "id": "glacier",
    "name": "Glacier",
    "bg": "#081522",
    "card": "#12273a",
    "accent": "#7ce0ff"
  }
];
const LEGACY_THEME_IDS = ["dark", "glass", "midnight", "oled", "aero", "dreamcore", "weirdcore", "mcweird", "newyear"];
const LEGACY_ACCENTS = {aero:"#1FA6F2", dreamcore:"#7FA8FF", weirdcore:"#B83232", mcweird:"#5C963C", newyear:"#D62D3A"};
const SWAPPED_THEMES = new Set(["aero", "dreamcore", "weirdcore", "mcweird", "newyear"]);
const usesLegacyArtwork = (id, legacyCollection) => legacyCollection !== SWAPPED_THEMES.has(id);
const LEGACY_WALLS = [["space", "Космос"], ["sunset", "Закат"], ["aurora", "Сияние"], ["stars", "Звездопад"], ["nebula", "Туманность"],
  ["aero", "Frutiger Aero"], ["dreamcore", "Dreamcore"], ["weirdcore", "Weirdcore"], ["mcweird", "Minecraft Weirdcore"], ["newyear", "Новогодний"]];
