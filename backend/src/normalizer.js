/**
 * Normalizes messy distributor package/case strings into canonical tags
 * (e.g., "0603 (1608 Metric)" -> "0603", "TO-236-3, SC-59, SOT-23-3" -> "SOT-23").
 */
export function normalizeFootprint(raw = "") {
  const s = String(raw).toUpperCase().trim();
  if (!s) return "Unknown";

  const patterns = [
    [/\b0201\b/, "0201"],
    [/\b0402\b/, "0402"],
    [/\b0603\b/, "0603"],
    [/\b0805\b/, "0805"],
    [/\b1206\b/, "1206"],
    [/\b1210\b/, "1210"],
    [/\b2512\b/, "2512"],
    [/SOT-?23-?6|TSOT-?23-?6/, "SOT-23-6"],
    [/SOT-?23-?5|TSOT-?23-?5|SC-?74A/, "SOT-23-5"],
    [/SOT-?23(-?3)?|TO-?236/, "SOT-23"],
    [/SOT-?223/, "SOT-223"],
    [/VSSOP-?8|MSOP-?8/, "VSSOP-8"],
    [/SOIC-?8|8-?SOIC|8-?SO\b/, "SOIC-8"],
    [/SOIC-?14|14-?SOIC/, "SOIC-14"],
    [/SOIC-?16|16-?SOIC/, "SOIC-16"],
    [/TSSOP-?(\d+)|(\d+)-?TSSOP/, (m) => `TSSOP-${m[1] || m[2]}`],
    [/(?:V|W|U|T|ML)?QFN-?(\d+)|(\d+)-?(?:V|W|U|T)?QFN|TDSON-?8/, (m) => {
      const pins = m[1] || m[2] || "8";
      return `QFN-${pins}`;
    }],
    [/LQFP-?(\d+)|(\d+)-?LQFP/, (m) => `LQFP-${m[1] || m[2]}`],
    [/TO-?220/, "TO-220"],
    [/TO-?252|DPAK/, "DPAK"],
    [/TO-?263|D2PAK/, "D2PAK"],
  ];

  for (const [regex, replacement] of patterns) {
    const match = s.match(regex);
    if (match) {
      return typeof replacement === "function" ? replacement(match) : replacement;
    }
  }

  return raw.trim().slice(0, 20);
}

export function normalizeLifecycle(raw = "") {
  const s = String(raw).toLowerCase();
  if (s.includes("obsolete") || s.includes("end of life") || s.includes("eol") || s.includes("discontinued")) {
    return "OBSOLETE";
  }
  if (s.includes("not for new") || s.includes("nrnd") || s.includes("last time buy")) {
    return "NRND";
  }
  if (s.includes("preliminary") || s.includes("new product")) {
    return "PRELIMINARY";
  }
  if (s.includes("active") || s.includes("in production")) {
    return "ACTIVE";
  }
  return "UNKNOWN";
}

export function inferCategory(categoryText = "", description = "") {
  const s = `${categoryText} ${description}`.toLowerCase();
  if (s.includes("resistor") || /\bres\b/.test(s)) return "RESISTOR";
  if (s.includes("capacitor") || /\bcap\b/.test(s) || s.includes("mlcc")) return "CAPACITOR";
  if (s.includes("op amp") || s.includes("op-amp") || s.includes("opamp") || s.includes("operational amplifier")) {
    return "OP_AMP";
  }
  if (s.includes("mosfet") || s.includes("fet - single") || s.includes("n-ch") || s.includes("p-ch")) {
    return "MOSFET";
  }
  if (s.includes("voltage regulator") || s.includes("ldo") || s.includes("reg linear") || s.includes("buck")) {
    return "VOLTAGE_REGULATOR";
  }
  if (s.includes("microcontroller") || s.includes("mcu")) return "MICROCONTROLLER";
  return "OTHER";
}

export function parsePrice(raw) {
  if (typeof raw === "number" && Number.isFinite(raw)) return raw;
  if (typeof raw !== "string") return null;
  const cleaned = raw.replace(/[^0-9.]/g, "");
  const num = Number.parseFloat(cleaned);
  return Number.isFinite(num) ? num : null;
}

export function parseStock(raw) {
  if (typeof raw === "number" && Number.isFinite(raw)) return Math.max(0, Math.trunc(raw));
  if (typeof raw !== "string") return 0;
  const match = raw.replace(/,/g, "").match(/\d+/);
  return match ? Number.parseInt(match[0], 10) : 0;
}

/**
 * Merges normalized Component objects from DigiKey and Mouser by MPN,
 * combining offers and unioning parametric attributes.
 */
export function mergeComponents(digiKeyList = [], mouserList = []) {
  const byMpn = new Map();

  const ingest = (component) => {
    const key = (component.mpn || "").trim().toUpperCase();
    if (!key) return;

    const existing = byMpn.get(key);
    if (!existing) {
      byMpn.set(key, {
        ...component,
        attributes: { ...component.attributes },
        offers: [...component.offers],
      });
      return;
    }

    // Merge offers without duplicating the same distributor
    for (const offer of component.offers) {
      const idx = existing.offers.findIndex((o) => o.distributor === offer.distributor);
      if (idx === -1) {
        existing.offers.push(offer);
      } else if (offer.stockCount > existing.offers[idx].stockCount) {
        existing.offers[idx] = offer;
      }
    }

    // Prefer richer metadata and merge attributes
    if (!existing.description && component.description) existing.description = component.description;
    if (existing.packageFootprint === "Unknown" && component.packageFootprint !== "Unknown") {
      existing.packageFootprint = component.packageFootprint;
    }
    if (existing.category === "OTHER" && component.category !== "OTHER") {
      existing.category = component.category;
    }
    if (existing.lifecycleStatus === "UNKNOWN" && component.lifecycleStatus !== "UNKNOWN") {
      existing.lifecycleStatus = component.lifecycleStatus;
    }
    if (!existing.imageUrl && component.imageUrl) {
      existing.imageUrl = component.imageUrl;
    }

    existing.attributes = { ...component.attributes, ...existing.attributes };
  };

  for (const part of digiKeyList) ingest(part);
  for (const part of mouserList) ingest(part);

  return Array.from(byMpn.values());
}
