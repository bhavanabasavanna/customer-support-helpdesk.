import { apiClient, ApiError, BASE_URL } from "./client";
import type { ApiErrorBody, Attachment } from "./types";

export const attachmentsApi = {
  list: (ticketId: number) => apiClient.get<Attachment[]>(`/api/tickets/${ticketId}/attachments`),

  remove: (ticketId: number, attachmentId: number) =>
    apiClient.delete<void>(`/api/tickets/${ticketId}/attachments/${attachmentId}`),

  downloadUrl: (ticketId: number, attachmentId: number) =>
    `${BASE_URL}/api/tickets/${ticketId}/attachments/${attachmentId}/download`,

  upload: (
    ticketId: number,
    file: File,
    uploadedByUserId: number | undefined,
    onProgress: (percent: number) => void,
  ): Promise<Attachment> =>
    new Promise((resolve, reject) => {
      const formData = new FormData();
      formData.append("file", file);
      if (uploadedByUserId) formData.append("uploadedByUserId", String(uploadedByUserId));

      const xhr = new XMLHttpRequest();
      xhr.open("POST", `${BASE_URL}/api/tickets/${ticketId}/attachments`);

      xhr.upload.onprogress = (event) => {
        if (event.lengthComputable) onProgress(Math.round((event.loaded / event.total) * 100));
      };

      xhr.onload = () => {
        let body: unknown = null;
        try {
          body = xhr.responseText ? JSON.parse(xhr.responseText) : null;
        } catch {
          // non-JSON response body, handled by the fallback error below
        }
        if (xhr.status >= 200 && xhr.status < 300) {
          resolve(body as Attachment);
        } else {
          reject(new ApiError((body as ApiErrorBody) ?? fallbackError(xhr.status), xhr.status));
        }
      };

      xhr.onerror = () => reject(new ApiError(fallbackError(0), 0));
      xhr.send(formData);
    }),
};

function fallbackError(status: number): ApiErrorBody {
  return {
    status,
    error: status === 0 ? "Network Error" : "Upload Failed",
    message: status === 0 ? "Could not reach the server. Is the backend running?" : "The upload failed.",
    path: "",
    timestamp: new Date().toISOString(),
    fieldErrors: null,
  };
}
