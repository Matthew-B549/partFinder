import {
  inferCategory,
  normalizeFootprint,
  normalizeLifecycle,
  parsePrice,
  parseStock,
} from "./normalizer.js";

const MOUSER_BASE_URL = "https://api.mouser.com/api/v1";

export function isMouserConfigured() {
  return Boolean(process.env.MOUSER_SEARCH_API_KEY);
}

async function mouserPost(path, body) {
  const apiKey = process.env.MOUSER_SEARCH_API_KEY;
  if (!apiKey) {
    throw new Error("Mouser API key is not configured");
  }

  const url = `${MOUSER_BASE_URL}${path}?apiKey=${encodeURIComponent(apiKey)}`;
  const resp = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });

  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`Mouser API ${path} failed (${resp.status}): ${errText}`);
  }
  return resp.json();
}

function normalizeMouserPart(part) {
  if (!part) return null;
  const mpn = part.ManufacturerPartNumber || "";
  if (!mpn) return null;

  const manufacturer = part.Manufacturer || "Unknown";
  const description = part.Description || "";
  const categoryName = part.Category || "";

  const attributes = {};
  let rawPackage = "";
  for (const attr of part.ProductAttributes || []) {
    const key = attr.AttributeName;
    const val = attr.AttributeValue;
    if (!key || !val) continue;
    attributes[key] = val;
    if (
      !rawPackage &&
      (key.toLowerCase().includes("package / case") ||
        key.toLowerCase().includes("case code"))
    ) {
      rawPackage = val;
    }
  }

  const lifecycleRaw = part.LifecycleStatus || "";
  const lifecycleStatus = normalizeLifecycle(lifecycleRaw);
  if (lifecycleRaw) {
    attributes["Lifecycle"] = lifecycleRaw;
  }

  const priceBreaks = (part.PriceBreaks || [])
    .map((tier) => ({
      minQuantity: Number(tier.Quantity) || 1,
      unitPrice: parsePrice(tier.Price),
      currency: tier.Currency || "USD",
    }))
    .filter((t) => t.unitPrice !== null)
    .sort((a, b) => a.minQuantity - b.minQuantity);

  const stockCount = parseStock(part.AvailabilityInStock ?? part.Availability);
  const moq = parseStock(part.Min) || 1;

  const offer = {
    distributor: "MOUSER",
    distributorPartNumber: part.MouserPartNumber || mpn,
    stockCount,
    priceBreaks,
    productUrl: part.ProductDetailUrl || "",
    datasheetUrl: part.DataSheetUrl || null,
    minimumOrderQuantity: moq,
  };

  return {
    mpn,
    manufacturer,
    description,
    category: inferCategory(categoryName, description),
    packageFootprint: normalizeFootprint(rawPackage || description),
    lifecycleStatus,
    imageUrl: part.ImagePath || null,
    attributes,
    offers: [offer],
  };
}

export async function searchMouser(query, { inStockOnly = false, limit = 20 } = {}) {
  if (!isMouserConfigured()) return [];

  const data = await mouserPost("/search/keyword", {
    SearchByKeywordRequest: {
      keyword: query,
      records: limit,
      startingRecord: 0,
      searchOptions: inStockOnly ? "InStock" : "None",
      searchWithYourSignUpLanguage: "false",
    },
  });

  const parts = data.SearchResults?.Parts || [];
  return parts.map(normalizeMouserPart).filter(Boolean);
}

export async function getMouserPart(mpn) {
  if (!isMouserConfigured()) return null;

  const data = await mouserPost("/search/partnumber", {
    SearchByPartRequest: {
      mouserPartNumber: mpn,
      partSearchOptions: "Exact",
    },
  });

  const parts = data.SearchResults?.Parts || [];
  const exact =
    parts.find((p) => (p.ManufacturerPartNumber || "").toUpperCase() === mpn.toUpperCase()) ||
    parts[0];
  return normalizeMouserPart(exact);
}
