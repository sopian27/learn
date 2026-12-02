import http from 'k6/http';
export const options = { vus: 50, duration: '3m' };
export default function () {
  http.get(`http://localhost:8080/sessions/user-${__VU}-${__ITER}`);
}