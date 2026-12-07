export type FcmDeliveryResult =
  | { status: "sent" }
  | { status: "token_invalid"; error: string }
  | { status: "failed"; error: string };

export interface PushDeliveryClient {
  sendNotification(params: {
    fcmToken: string;
    title: string;
    body: string;
    data: Record<string, string>;
  }): Promise<FcmDeliveryResult>;
}

/**
 * Firebase Cloud Messaging HTTP v1 client.
 * Requires FCM_PROJECT_ID and a short-lived/rotated FCM_ACCESS_TOKEN secret.
 * Never stores service-account credentials in Android.
 */
export class FcmPushClient implements PushDeliveryClient {
  constructor(
    private readonly projectId?: string,
    private readonly accessToken?: string
  ) {}

  async sendNotification(params: {
    fcmToken: string;
    title: string;
    body: string;
    data: Record<string, string>;
  }): Promise<FcmDeliveryResult> {
    if (!this.projectId || !this.accessToken) {
      return { status: "failed", error: "FCM credentials not configured" };
    }

    const endpoint = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(this.projectId)}/messages:send`;
    try {
      const response = await fetch(endpoint, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${this.accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token: params.fcmToken,
            notification: {
              title: params.title,
              body: params.body,
            },
            data: params.data,
          },
        }),
      });

      if (response.ok) {
        return { status: "sent" };
      }

      const errorText = await response.text();
      if (
        response.status === 404 ||
        errorText.includes("UNREGISTERED") ||
        errorText.includes("INVALID_ARGUMENT")
      ) {
        return { status: "token_invalid", error: `HTTP ${response.status}` };
      }

      return { status: "failed", error: `HTTP ${response.status}` };
    } catch (err: unknown) {
      return {
        status: "failed",
        error: err instanceof Error ? err.message : "Network error",
      };
    }
  }
}
