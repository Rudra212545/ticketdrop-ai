import axios from 'axios';

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1',
  headers: {
    'Content-Type': 'application/json',
  },
});

let inFlightCount = 0;
let slowTimer: ReturnType<typeof setTimeout> | null = null;
let isColdStartVisible = false;

function notifyColdStart(active: boolean) {
  if (isColdStartVisible === active) return;
  isColdStartVisible = active;
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new CustomEvent('td:cold-start', { detail: active }));
  }
}

function onRequestStart() {
  inFlightCount += 1;
  if (inFlightCount === 1 && !slowTimer) {
    slowTimer = setTimeout(() => {
      if (inFlightCount > 0) {
        notifyColdStart(true);
      }
    }, 4000);
  }
}

function onRequestEnd() {
  inFlightCount = Math.max(0, inFlightCount - 1);
  if (inFlightCount === 0) {
    if (slowTimer) {
      clearTimeout(slowTimer);
      slowTimer = null;
    }
    notifyColdStart(false);
  }
}

apiClient.interceptors.request.use((config) => {
  onRequestStart();
  const token = localStorage.getItem('td_access_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => {
    onRequestEnd();
    return response;
  },
  (error) => {
    onRequestEnd();
    return Promise.reject(error);
  }
);
