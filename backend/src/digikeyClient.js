import {
  inferCategory,
  normalizeFootprint,
  normalizeLifecycle,
  parsePrice,
  parseStock,
} from "./normalizer.js";

let cachedToken = null;
let tokenExpiresAtMs = 0;

function getBaseUrl() {
  const useSandbox = String(process.env.DIGIKEY_USE_SANDBOX || "false").toLowerCase() === "true";
  return useSandbox ? "https://sandbox-api.digikey.com" : "https://api.digikey.com";
}

export function isDigiKeyConfigured() {
  return Boolean(process.env.DIGIKEY_CLIENT_ID && process.env.DIGIKEY_CLIENT_SECRET);
}

/**
 * Acquires and caches a DigiKey OAuth2 client_credentials bearer token,
 * automatically refreshing 60 seconds before expiry.
 */
async function getAccessToken() {
  const now = Date.now();
  if (cachedToken && now < tokenExpiresAtMs - 60_000) {
    return cachedToken;
  }

  const clientId = process.env.DIGIKEY_CLIENT_ID;
  const clientSecret = process.env.DIGIKEY_CLIENT_SECRET;
  if (!clientId || !clientSecret) {
    throw new Error("DigiKey credentials are not configured");
  }

  const body = new URLSearchParams({
    client_id: clientId,
    client_secret: clientSecret,
    grant_type: "client_credentials",
  });

  const resp = await fetch(`${getBaseUrl()}/v1/oauth2/token`, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body,
  });

  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`DigiKey OAuth2 token failed (${resp.status}): ${errText}`);
  }

  const data = await resp.json();
  cachedToken = data.access_token;
  const expiresInSec = Number(data.expires_in) || 600;
  tokenExpiresAtMs = now + expiresInSec * 1000;
  return cachedToken;
}

async function digiKeyFetch(path, options = {}) {
  const token = await getAccessToken();
  const resp = await fetch(`${getBaseUrl()}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
      "X-DIGIKEY-Client-Id": process.env.DIGIKEY_CLIENT_ID,
      "X-DIGIKEY-Locale-Site": "US",
      "X-DIGIKEY-Locale-Language": "en",
      "X-DIGIKEY-Locale-Currency": "USD",
      ...(options.headers || {}),
    },
  });

  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`DigiKey API ${path} failed (${resp.status}): ${errText}`);
  }
  return resp.json();
}

function normalizeDigiKeyProduct(product) {
  if (!product) return null;

  const mpn = product.ManufacturerProductNumber || "";
  if (!mpn) return null;

  const manufacturer = product.Manufacturer?.Name || "Unknown";
  const description =
    product.Description?.ProductDescription ||
    product.Description?.DetailedDescription ||
    "";
  const categoryName = product.Category?.Name || "";

  // Extract parametric attributes
  const attributes = {};
  let rawPackage = "";
  for (const param of product.Parameters || []) {
    const key = param.ParameterText;
    const val = param.ValueText;
    if (!key || !val) continue;
    attributes[key] = val;
    if (
      !rawPackage &&
      (key.toLowerCase().includes("package / case") ||
        key.toLowerCase().includes("supplier device package"))
    ) {
      rawPackage = val;
    }
  }

  const lifecycleRaw = product.ProductStatus?.Status || "";
  const lifecycleStatus = normalizeLifecycle(lifecycleRaw);
  if (lifecycleRaw) {
    attributes["Lifecycle"] = lifecycleRaw;
  }

  // Pick Cut Tape / Digi-Reel / lowest-MOQ variation for prototyping
  const variations = product.ProductVariations || [];
  const preferredVariation =
    variations.find((v) =>
      String(v.PackageType?.Name || "").toLowerCase().includes("cut tape")
    ) ||
    variations.sort((a, b) => (a.MinimumOrderQuantity || 1) - (b.MinimumOrderQuantity || 1))[0];

  const rawPricing = preferredVariation?.StandardPricing || product.StandardPricing || [];
  const priceBreaks = rawPricing
    .map((tier) => ({
      minQuantity: Number(tier.BreakQuantity) || 1,
      unitPrice: parsePrice(tier.UnitPrice),
      currency: "USD",
    }))
    .filter((t) => t.unitPrice !== null)
    .sort((a, b) => a.minQuantity - b.minQuantity);

  const offer = {
    distributor: "DIGIKEY",
    distributorPartNumber: preferredVariation?.DigiKeyProductNumber || mpn,
    stockCount: parseStock(
      preferredVariation?.QuantityAvailableforPackageType ?? product.QuantityAvailable
    ),
    priceBreaks,
    productUrl: product.ProductUrl || "",
    datasheetUrl: product.DatasheetUrl || null,
    minimumOrderQuantity: Number(preferredVariation?.MinimumOrderQuantity) || 1,
  };

  return {
    mpn,
    manufacturer,
    description,
    category: inferCategory(categoryName, description),
    packageFootprint: normalizeFootprint(rawPackage || description),
    lifecycleStatus,
    imageUrl: product.PhotoUrl || null,
    attributes,
    offers: [offer],
  };
}

export async function searchDigiKey(query, { inStockOnly = false, limit = 20 } = {}) {
  if (!isDigiKeyConfigured()) return [];

  const payload = {
    Keywords: query,
    Limit: limit,
    Offset: 0,
    FilterOptionsRequest: inStockOnly ? { MarketPlaceFilter: "ExcludeMarketPlace" } : undefined,
  };

  const data = await digiKeyFetch("/products/v4/search/keyword", {
    method: "POST",
    body: JSON.stringify(payload),
  });

  const products = data.Products || [];
  return products.map(normalizeDigiKeyProduct).filter(Boolean);
}

export async function getDigiKeyPart(mpn) {
  if (!isDigiKeyConfigured()) return null;

  const encoded = encodeURIComponent(mpn);
  const data = await digiKeyFetch(`/products/v4/search/${encoded}/productdetails`, {
    method: "GET",
  });

  return normalizeDigiKeyProduct(data.Product || data);
}
