import { PropertyRepository } from "../repositories/propertyRepository.js";
import {
  NeighborhoodDto,
  PaginatedPropertiesResult,
  PropertyDto,
  PropertyQueryFilters,
} from "../types/property.js";

export class PropertyService {
  constructor(private readonly repository: PropertyRepository) {}

  async health(): Promise<{ status: "ok" | "degraded"; database: boolean }> {
    const dbOk = await this.repository.checkHealth();
    return {
      status: dbOk ? "ok" : "degraded",
      database: dbOk,
    };
  }

  listProperties(filters: PropertyQueryFilters): Promise<PaginatedPropertiesResult> {
    return this.repository.findProperties(filters);
  }

  getPropertyById(id: string): Promise<PropertyDto | null> {
    return this.repository.findById(id);
  }

  listNeighborhoods(): Promise<NeighborhoodDto[]> {
    return this.repository.listNeighborhoods();
  }
}
