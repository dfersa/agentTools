import http from './http';

/** 工单列表;status 为空串或 undefined 时不过滤。 */
export function listTickets(status) {
  return http.get('/tickets', { params: status ? { status } : {} });
}

/** 创建工单 {bot, title, content} → 返回 Ticket。 */
export function createTicket(payload) {
  return http.post('/tickets', payload);
}

/** 编辑工单(running 不可)→ 返回更新后的 Ticket。 */
export function updateTicket(id, payload) {
  return http.put(`/tickets/${id}`, payload);
}

/** 删除工单(running 不可)→ 204,返回 null。 */
export function deleteTicket(id) {
  return http.delete(`/tickets/${id}`);
}
