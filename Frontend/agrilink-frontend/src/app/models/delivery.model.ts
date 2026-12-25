export type DeliveryStatus =
  | 'PENDING'
  | 'ASSIGNED'
  | 'PICKED_UP'
  | 'IN_TRANSIT'
  | 'DELIVERED'
  | 'FAILED'
  | 'CANCELLED';

export interface CreateDeliveryRequest {
  orderId: string;
  clientId: string;
  deliveryAddress: string;
  expectedDeliveryDate: string;
}

export interface AssignTransporterRequest {
  transporterId: string;
}

export interface UpdateDeliveryInfoRequest {
  deliveryAddress?: string;
  expectedDeliveryDate?: string;
}

export interface UpdateDeliveryStatusRequest {
  status: DeliveryStatus;
  failureReason?: string;
}

export interface DeliveryResponse {
  id: string;
  orderId: string;
  clientId: string;
  transporterId: string | null;
  deliveryAddress: string;
  expectedDeliveryDate: string;
  status: DeliveryStatus;
  createdAt: string;
  updatedAt: string;
  deliveredAt: string | null;
  failureReason: string | null;
}

export interface TrackingEventResponse {
  id: string;
  status: DeliveryStatus;
  eventDate: string;
  description: string;
  updatedBy: string | null;
}

export interface ApiErrorResponse {
  timestamp?: string;
  status: number;
  error: string;
  message: string;
  path?: string;
  validationErrors?: Record<string, string>;
}
