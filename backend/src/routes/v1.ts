import { PropertyService } from "../services/propertyService.js";
import { jsonError, jsonOk } from "../utils/response.js";
import { propertyIdSchema, validatePropertyQuery } from "../validators/propertyQuery.js";

export async function handleV1Routes(
  request: Request,
  url: URL,
  service: PropertyService,
  corsHeaders: Record<string, string>,
  environment: string
): Promise<Response> {
  if (request.method !== "GET" && request.method !== "HEAD") {
    return jsonError("METHOD_NOT_ALLOWED", "Only GET and HEAD requests are supported", 405, {
      ...corsHeaders,
      Allow: "GET, HEAD, OPTIONS",
    });
  }

  const path = url.pathname;

  if (path === "/api/v1/health") {
    const health = await service.health();
    return jsonOk(
      {
        status: health.status,
        database: health.database,
        environment,
        timestamp: new Date().toISOString(),
      },
      health.database ? 200 : 503,
      corsHeaders
    );
  }

  if (path === "/api/v1/neighborhoods") {
    const neighborhoods = await service.listNeighborhoods();
    return jsonOk(neighborhoods, 200, corsHeaders, { total: neighborhoods.length });
  }

  if (path === "/api/v1/properties/featured") {
    const validated = validatePropertyQuery(url.searchParams, {
      defaultLimit: 10,
      featuredOnly: true,
    });
    if (!validated.success) {
      return jsonError("VALIDATION_ERROR", validated.message, 400, corsHeaders, validated.issues);
    }
    const result = await service.listProperties(validated.data);
    return jsonOk(result, 200, corsHeaders);
  }

  if (path === "/api/v1/properties/latest") {
    const validated = validatePropertyQuery(url.searchParams, { defaultLimit: 10 });
    if (!validated.success) {
      return jsonError("VALIDATION_ERROR", validated.message, 400, corsHeaders, validated.issues);
    }
    const result = await service.listProperties({ ...validated.data, sort: "NEWEST" });
    return jsonOk(result, 200, corsHeaders);
  }

  if (path === "/api/v1/properties" || path === "/api/v1/search") {
    const validated = validatePropertyQuery(url.searchParams);
    if (!validated.success) {
      return jsonError("VALIDATION_ERROR", validated.message, 400, corsHeaders, validated.issues);
    }
    const result = await service.listProperties(validated.data);
    return jsonOk(result, 200, corsHeaders);
  }

  if (path.startsWith("/api/v1/properties/")) {
    const rawId = decodeURIComponent(path.slice("/api/v1/properties/".length));
    const idCheck = propertyIdSchema.safeParse(rawId);
    if (!idCheck.success) {
      return jsonError(
        "INVALID_PROPERTY_ID",
        "Invalid property ID format",
        400,
        corsHeaders,
        idCheck.error.issues.map((i) => i.message)
      );
    }

    const property = await service.getPropertyById(idCheck.data);
    if (!property) {
      return jsonError("NOT_FOUND", "Property not found", 404, corsHeaders);
    }
    return jsonOk(property, 200, corsHeaders);
  }

  return jsonError("NOT_FOUND", "Endpoint not found", 404, corsHeaders);
}
