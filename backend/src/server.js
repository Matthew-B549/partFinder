import "dotenv/config";
import express from "express";
import { getDigiKeyPart, isDigiKeyConfigured, searchDigiKey } from "./digikeyClient.js";
import { getMouserPart, isMouserConfigured, searchMouser } from "./mouserClient.js";
import { mergeComponents } from "./normalizer.js";

const app = express();
app.use(express.json());

const PORT = process.env.PORT || 8080;
const CACHE_TTL_MS = 5 * 60 * 1000;
const responseCache = new Map();

function getCached(key) {
  const entry = responseCache.get(key);
  if (!entry) return null;
  if (Date.now() > entry.expiresAt) {
    responseCache.delete(key);
    return null;
  }
  return entry.value;
}

function setCached(key, value) {
  responseCache.set(key, { value, expiresAt: Date.now() + CACHE_TTL_MS });
}

function applyPostFilters(components, filter = {}) {
  const footprints = new Set((filter.footprints || []).map((f) => f.toUpperCase()));
  const categories = new Set((filter.categories || []).map((c) => c.toUpperCase()));
  const distributors = new Set((filter.distributors || []).map((d) => d.toUpperCase()));
  const lifecycles = new Set((filter.lifecycleStatuses || []).map((l) => l.toUpperCase()));
  const inStockOnly = Boolean(filter.inStockOnly);

  return components.filter((part) => {
    if (footprints.size > 0 && !footprints.has(part.packageFootprint.toUpperCase())) return false;
    if (categories.size > 0 && !categories.has(part.category.toUpperCase())) return false;
    if (lifecycles.size > 0 && !lifecycles.has(part.lifecycleStatus.toUpperCase())) return false;
    if (distributors.size > 0 && !part.offers.some((o) => distributors.has(o.distributor))) {
      return false;
    }
    if (inStockOnly) {
      const relevantOffers =
        distributors.size > 0
          ? part.offers.filter((o) => distributors.has(o.distributor))
          : part.offers;
      if (!relevantOffers.some((o) => o.stockCount > 0)) return false;
    }
    return true;
  });
}

async function handleSearch(params, res) {
  const query = String(params.query || "").trim();
  if (!query) {
    return res.json({ components: [], totalCount: 0, cached: false });
  }

  const cacheKey = `search:${JSON.stringify(params)}`;
  const hit = getCached(cacheKey);
  if (hit) {
    return res.json({ components: hit, totalCount: hit.length, cached: true });
  }

  const [dkResult, mouserResult] = await Promise.allSettled([
    searchDigiKey(query, { inStockOnly: Boolean(params.inStockOnly) }),
    searchMouser(query, { inStockOnly: Boolean(params.inStockOnly) }),
  ]);

  if (dkResult.status === "rejected") {
    console.warn("[DigiKey search error]", dkResult.reason?.message || dkResult.reason);
  }
  if (mouserResult.status === "rejected") {
    console.warn("[Mouser search error]", mouserResult.reason?.message || mouserResult.reason);
  }

  const dkParts = dkResult.status === "fulfilled" ? dkResult.value : [];
  const mouserParts = mouserResult.status === "fulfilled" ? mouserResult.value : [];

  const merged = applyPostFilters(mergeComponents(dkParts, mouserParts), params);
  setCached(cacheKey, merged);

  return res.json({
    components: merged,
    totalCount: merged.length,
    cached: false,
  });
}

app.get("/health", (_req, res) => {
  res.json({
    status: "ok",
    digikeyConfigured: isDigiKeyConfigured(),
    mouserConfigured: isMouserConfigured(),
  });
});

// Primary search endpoints
app.post("/api/search", (req, res) => handleSearch(req.body || {}, res));
app.get("/api/search", (req, res) =>
  handleSearch(
    {
      query: req.query.q || req.query.query || "",
      inStockOnly: req.query.inStockOnly === "true",
      footprints: req.query.footprint ? [String(req.query.footprint)] : [],
    },
    res
  )
);

// Exact MPN detail lookup merged across DigiKey + Mouser
app.get("/api/part/:mpn", async (req, res) => {
  const mpn = String(req.params.mpn || "").trim();
  if (!mpn) return res.status(400).json({ error: "MPN is required" });

  const cacheKey = `part:${mpn.toUpperCase()}`;
  const hit = getCached(cacheKey);
  if (hit) return res.json(hit);

  const [dkResult, mouserResult] = await Promise.allSettled([
    getDigiKeyPart(mpn),
    getMouserPart(mpn),
  ]);

  const dkPart = dkResult.status === "fulfilled" && dkResult.value ? [dkResult.value] : [];
  const mouserPart =
    mouserResult.status === "fulfilled" && mouserResult.value ? [mouserResult.value] : [];

  const merged = mergeComponents(dkPart, mouserPart);
  if (merged.length === 0) {
    return res.status(404).json({ error: `Component ${mpn} not found` });
  }

  setCached(cacheKey, merged[0]);
  return res.json(merged[0]);
});

// Parametric replacement search (same category + normalized footprint)
app.post("/api/replacements", async (req, res) => {
  const { referenceMpn = "", category = "", packageFootprint = "" } = req.body || {};
  const query = `${category.replace("_", " ")} ${packageFootprint}`.trim();
  if (!query) {
    return res.json({ components: [], totalCount: 0, cached: false });
  }

  const [dkResult, mouserResult] = await Promise.allSettled([
    searchDigiKey(query, { inStockOnly: true }),
    searchMouser(query, { inStockOnly: true }),
  ]);

  const dkParts = dkResult.status === "fulfilled" ? dkResult.value : [];
  const mouserParts = mouserResult.status === "fulfilled" ? mouserResult.value : [];

  const candidates = mergeComponents(dkParts, mouserParts).filter(
    (c) =>
      c.mpn.toUpperCase() !== String(referenceMpn).toUpperCase() &&
      (!packageFootprint ||
        c.packageFootprint.toUpperCase() === String(packageFootprint).toUpperCase())
  );

  return res.json({
    components: candidates,
    totalCount: candidates.length,
    cached: false,
  });
});

app.listen(PORT, () => {
  console.log(`PartFinder proxy listening on http://localhost:${PORT}`);
  console.log(
    `Distributors -> DigiKey: ${isDigiKeyConfigured() ? "configured" : "not configured"}, Mouser: ${
      isMouserConfigured() ? "configured" : "not configured"
    }`
  );
});
