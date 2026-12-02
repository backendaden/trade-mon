import { vi } from 'vitest';

/** Stateful API fake: persistence lives on the server, independently of browser storage. */
export function scheduleServer() {
  const accounts = new Map();
  const server = { userId: 7, fail: null, pause: null, calls: [], accounts };
  server.data = (id = server.userId) => {
    if (!accounts.has(id)) accounts.set(id, { slots: [], off: [], jobs: [] });
    return accounts.get(id);
  };
  const reply = (status, body) => ({ ok: status >= 200 && status < 300, status,
    json: async () => structuredClone(body) });
  server.fetch = vi.fn(async (url, options = {}) => {
    const method = options.method || 'GET';
    const path = new URL(url).pathname;
    const body = options.body ? JSON.parse(options.body) : null;
    const call = { path, method, body, options };
    server.calls.push(call);
    if (path === '/api/users/logout') { server.userId = null; return reply(204); }
    if (path === '/api/users/login') { server.userId = 7; return reply(200, { id: 7, role: 'contractor', username: 'test' }); }

    if (server.pause) await server.pause;
    const failure = server.fail?.(call);
    if (failure && typeof failure !== 'number') throw failure;
    if (failure) return reply(failure, { message: server.failureMessage || 'Server rejected this request.' });
    if (server.userId == null) return reply(401, {});
    const data = server.data();
    if (path.startsWith('/api/scheduled-jobs')) {
      if (method === 'GET') return reply(200, data.jobs);
      const cancel = path.endsWith('/cancel-schedule');
      const id = Number(path.split('/').at(cancel ? -2 : -1));
      const job = data.jobs.find(item => item.id === id);
      if (!job) return reply(404, { message: 'Job unavailable.' });
      if (job.version !== body.version) return reply(409, { message: 'Schedule changed. Reload jobs.' });
      if (cancel) {
        Object.assign(job, { scheduledDate: null, endDate: null, startTime: null, endTime: null, version: job.version + 1 });
        return reply(200, job);
      }
      Object.assign(job, body, { version: job.version + 1, endDate: body.scheduledDate });
      return reply(200, job);
    }
    if (!path.startsWith('/api/contractor-schedule')) return reply(200, []);
    const [, resource, key] = path.split('/').slice(2);
    if (method === 'GET') return reply(200, resource === 'availability' ? data.slots : data.off.map((offDate) => ({ offDate })));
    if (resource === 'availability') {
      const day = key || body.dayOfWeek;
      const index = data.slots.findIndex((slot) => slot.dayOfWeek === day);
      if (method === 'POST' && index >= 0) return reply(409, {});
      if (method === 'PUT' && index < 0) return reply(404, {});
      const saved = { ...body, contractorId: server.userId };
      if (index < 0) data.slots.push(saved); else data.slots[index] = saved;
      return reply(method === 'POST' ? 201 : 200, saved);
    }
    if (method === 'POST') {
      if (data.off.includes(body.offDate)) return reply(409, {});
      data.off.push(body.offDate);
      return reply(201, body);
    }
    if (!data.off.includes(key)) return reply(404, {});
    data.off = data.off.filter((date) => date !== key);
    return reply(204);
  });
  vi.stubGlobal('fetch', server.fetch);
  return server;
}
