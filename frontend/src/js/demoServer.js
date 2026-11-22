/**
 * Demo mode: lets the whole app run with the Spring Boot backend switched off.
 *
 * How it works: every page calls fetch('http://localhost:8080/...'). This file
 * wraps fetch. If the backend answers, nothing changes. The first time the
 * backend cannot be reached, demo mode switches on and requests to the API are
 * answered here instead, from data kept in this browser (localStorage).
 *
 * The matching formula is the same one MatchingService.java uses:
 * 40% distance, 35% experience, 25% rating. For a saved project whose
 * description has words to match, skill fit joins in: 30% skill fit,
 * 30% distance, 20% experience, 20% rating (see SkillMatcher.java).
 *
 * Demo accounts (password for all of them is demo123):
 *   customer:    demo_customer
 *   contractors: janedoe, sparky_sam, volt_vera (Electrical)
 *                pete_plumbing (Plumbing), coolair_cathy (HVAC),
 *                tile_tom (Tiling/Flooring),
 *                bobthebuilder, maple_carpentry (General Carpentry)
 */

const API_BASE = 'http://localhost:8080';
// v2 added contractor skills; bumping the key reseeds old demo data once.
const STORAGE_KEY = 'trademon-demo-db-v2';
const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];
const UNAVAILABLE = 'This feature is not available in demo mode yet.';

let demoActive = false;
let memoryDb = null;

/* ------------------------------------------------------------------ */
/* Storage                                                             */
/* ------------------------------------------------------------------ */

function seedDatabase() {
  const contractor = (id, username, trade, serviceArea, experienceYears, skills = [], bio = null) => ({
    id, username, password: 'demo123', role: 'contractor', trade, serviceArea, experienceYears, skills, bio,
  });

  return {
    users: [
      { id: 1, username: 'demo_customer', password: 'demo123', role: 'customer', trade: null, serviceArea: '16057', experienceYears: null },
      contractor(2, 'janedoe', 'Electrical', '16057', 5, ['Lighting', 'Outlets and switches']),
      contractor(3, 'sparky_sam', 'Electrical', '16001', 11, ['Panel upgrades', 'EV chargers']),
      contractor(4, 'pete_plumbing', 'Plumbing', '16046', 12, ['Water heaters', 'Leak repair', 'Drains']),
      contractor(5, 'coolair_cathy', 'HVAC', '16101', 6, ['Central air', 'Furnaces']),
      contractor(6, 'tile_tom', 'Tiling/Flooring', '16057', 15, ['Bathroom tile', 'Hardwood floors']),
      contractor(7, 'bobthebuilder', 'General Carpentry', '16001', 8, ['Decks', 'Framing']),
      contractor(8, 'maple_carpentry', 'General Carpentry', '16057', 3, ['Roofing', 'Gutters', 'Siding'],
        'Shingle roofs, flashing around chimneys and vents, and gutter work.'),
      contractor(9, 'volt_vera', 'Electrical', '16046', 2, ['Generators']),
    ],
    ratings: [
      { id: 1, contractorId: 2, customerId: 1, stars: 5, comment: null },
      { id: 2, contractorId: 2, customerId: 1, stars: 4, comment: null },
      { id: 3, contractorId: 3, customerId: 1, stars: 4, comment: null },
      { id: 4, contractorId: 4, customerId: 1, stars: 5, comment: null },
      { id: 5, contractorId: 4, customerId: 1, stars: 5, comment: null },
      { id: 6, contractorId: 7, customerId: 1, stars: 3, comment: null },
      { id: 7, contractorId: 6, customerId: 1, stars: 4, comment: null },
    ],
    projects: [],
  };
}

function loadDatabase() {
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY);
    if (saved) return JSON.parse(saved);
  } catch {
    // Storage blocked or unreadable: fall through to the in-memory copy.
  }
  if (!memoryDb) memoryDb = seedDatabase();
  return memoryDb;
}

function saveDatabase(db) {
  memoryDb = db;
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(db));
  } catch {
    // Not fatal: the in-memory copy still lasts until the page reloads.
  }
}

function nextId(rows) {
  return rows.reduce((highest, row) => Math.max(highest, row.id), 0) + 1;
}

function resetDemoData() {
  memoryDb = null;
  try {
    window.localStorage.removeItem(STORAGE_KEY);
  } catch {
    // Nothing to clear.
  }
  window.location.href = '/';
}

/* ------------------------------------------------------------------ */
/* Matching (same formula as MatchingService.java)                     */
/* ------------------------------------------------------------------ */

function distanceScore(customerZip, contractorZip) {
  const isZip = (value) => typeof value === 'string' && /^-?\d+$/.test(value.trim());
  if (!isZip(customerZip) || !isZip(contractorZip)) return 0;
  const gap = Math.abs(Number(customerZip.trim()) - Number(contractorZip.trim()));
  return Math.max(100 - gap, 0);
}

function experienceScore(years) {
  if (years === null || years === undefined) return 0;
  return (Math.min(years, 20) / 20) * 100;
}

function averageRating(db, contractorId) {
  const ratings = db.ratings.filter((rating) => rating.contractorId === contractorId);
  if (ratings.length === 0) return 2.5;
  return ratings.reduce((sum, rating) => sum + rating.stars, 0) / ratings.length;
}

/* Skill fit: a copy of SkillMatcher.java. Keep the two in step. */
const IGNORED_WORDS = new Set([
  'the', 'and', 'for', 'with', 'our', 'your', 'you', 'are', 'was', 'were', 'has', 'have', 'had',
  'this', 'that', 'there', 'their', 'them', 'they', 'from', 'into', 'out', 'but', 'not', 'all',
  'any', 'some', 'can', 'will', 'would', 'could', 'should', 'need', 'needs', 'want', 'wants',
  'like', 'also', 'just', 'get', 'got', 'done', 'about', 'over', 'under', 'very', 'more', 'much',
  'new', 'old', 'home', 'house', 'work', 'job', 'jobs', 'project', 'fix', 'repair', 'repairs',
  'replace', 'install', 'help', 'please', 'year', 'years', 'experience', 'service', 'services',
]);

function stem(word) {
  let result = word;
  if (result.endsWith('ing') && result.length > 5) result = result.slice(0, -3);
  else if (result.endsWith('ed') && result.length > 4) result = result.slice(0, -2);
  else if (result.endsWith('s') && !result.endsWith('ss') && result.length > 3) result = result.slice(0, -1);
  if (result.endsWith('e') && result.length > 3) result = result.slice(0, -1);
  return result;
}

function words(text) {
  return new Set(String(text || '').toLowerCase().split(/[^a-z0-9]+/)
    .filter((word) => word.length >= 3 && !IGNORED_WORDS.has(word))
    .map(stem));
}

function skillFit(projectWords, skills, bio) {
  const matchedSkills = skills.filter((skill) => {
    const skillWords = [...words(skill)];
    return skillWords.length > 0 && skillWords.every((word) => projectWords.has(word));
  });
  const shared = [...words(bio)].filter((word) => projectWords.has(word)).length;

  let score = matchedSkills.length === 0 ? 0 : 70 + 15 * (matchedSkills.length - 1);
  score += Math.min(30, 10 * shared);
  return { score: Math.min(100, score), matchedSkills };
}

function findMatches(db, trade, customerZip, projectText = '') {
  const projectWords = words(projectText);
  const useSkills = projectWords.size > 0;

  return db.users
    .filter((user) => user.role === 'contractor' && user.trade === trade)
    .map((contractor) => {
      const rating = averageRating(db, contractor.id);
      const skills = contractor.skills || [];
      const distance = distanceScore(customerZip, contractor.serviceArea);
      const experience = experienceScore(contractor.experienceYears);
      const fit = useSkills ? skillFit(projectWords, skills, contractor.bio) : { score: 0, matchedSkills: [] };
      const score = useSkills
        ? fit.score * 0.3 + distance * 0.3 + experience * 0.2 + ((rating / 5) * 100) * 0.2
        : distance * 0.4 + experience * 0.35 + ((rating / 5) * 100) * 0.25;

      return {
        skills,
        matchedSkills: fit.matchedSkills,
        contractorId: contractor.id,
        username: contractor.username,
        trade: contractor.trade,
        serviceArea: contractor.serviceArea,
        experienceYears: contractor.experienceYears,
        averageRating: rating,
        matchScore: Math.round(score * 10) / 10,
      };
    })
    .sort((a, b) => b.matchScore - a.matchScore);
}

/* ------------------------------------------------------------------ */
/* Responses                                                           */
/* ------------------------------------------------------------------ */

function jsonResponse(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const failure = (status, message) => jsonResponse(status, { message });

function projectResponse(db, project) {
  const customer = db.users.find((user) => user.id === project.customerId);
  return {
    ...project,
    customerUsername: customer ? customer.username : 'Unknown customer',
    quoteCount: 0,
  };
}

/* ------------------------------------------------------------------ */
/* Routes                                                              */
/* ------------------------------------------------------------------ */

function handleUsers(db, method, path, body) {
  if (method === 'GET' && path === '/api/users') {
    return jsonResponse(200, db.users);
  }

  if (method === 'POST' && path === '/api/users/login') {
    const login = (body.login || body.username || '').trim().toLowerCase();
    const match = db.users.find(
      (user) => (user.username.toLowerCase() === login || (user.email || '').toLowerCase() === login)
        && user.password === body.password,
    );
    if (!match) return failure(401, 'That username or email and password do not match. Check both and try again.');
    return jsonResponse(200, match);
  }

  if (method === 'POST' && path === '/api/users/signup') {
    const username = (body.username || '').trim();
    const password = body.password || '';
    if (!username || !password) {
      return failure(400, 'Enter a username and a password.');
    }
    if (db.users.some((user) => user.username === username)) {
      return failure(400, 'That username is already taken. Try a different one.');
    }

    const isContractor = body.role === 'contractor';
    const user = {
      id: nextId(db.users),
      username,
      password,
      email: (body.email || '').trim() || null,
      role: isContractor ? 'contractor' : 'customer',
      trade: isContractor ? body.trade || null : null,
      serviceArea: body.serviceArea || null,
      experienceYears: isContractor ? body.experienceYears ?? 0 : null,
      skills: isContractor && Array.isArray(body.skills) ? body.skills : [],
      bio: isContractor ? (body.bio || '').trim() || null : null,
    };
        db.users.push(user);
    saveDatabase(db);
    return jsonResponse(200, user);
  }

  const profile = path.match(/^\/api\/users\/(\d+)$/);
  if (method === 'PUT' && profile) {
    return updateProfile(db, Number(profile[1]), body);
  }

  return null;
}

/** Profile edits: ZIP for everyone, plus trade and experience for contractors. */
function updateProfile(db, id, changes) {
  const user = db.users.find((item) => item.id === id);
  if (!user) return failure(404, 'That account no longer exists. Log in again.');

  const zip = (changes.serviceArea || '').trim();
  if (!/^\d{5}$/.test(zip)) return failure(400, 'Enter a 5 digit ZIP code, for example 16057.');

  if (user.role === 'contractor') {
    const years = changes.experienceYears;
    if (!TRADES.includes(changes.trade)) return failure(400, 'Choose one of the five supported trades.');
    if (!Number.isInteger(years) || years < 0 || years > 60) {
      return failure(400, 'Enter years of experience from 0 to 60.');
    }
    user.trade = changes.trade;
    user.experienceYears = years;
    user.skills = Array.isArray(changes.skills) ? changes.skills : [];
    user.bio = (changes.bio || '').trim() || null;
  }

  user.serviceArea = zip;
  saveDatabase(db);
  return jsonResponse(200, user);
}

function handleMatch(db, method, path, params) {
  if (method === 'GET' && path === '/api/match') {
    return jsonResponse(200, findMatches(db, params.get('trade'), params.get('zip')));
  }
  return null;
}

function handleRatings(db, method, path, body) {
  if (method === 'POST' && path === '/api/ratings') {
    const stars = Number(body.stars);
    if (!Number.isInteger(stars) || stars < 1 || stars > 5) {
      return failure(400, 'Choose a rating from 1 to 5 stars.');
    }
    const rating = {
      id: nextId(db.ratings),
      contractorId: body.contractorId,
      customerId: body.customerId,
      stars,
      comment: body.comment || null,
    };
    db.ratings.push(rating);
    saveDatabase(db);
    return jsonResponse(200, rating);
  }
  return null;
}

function openProject(db, body) {
  const customer = db.users.find((user) => user.id === body.customerId);
  if (!customer || customer.role !== 'customer') {
    return failure(400, 'Log in as a customer before opening a project request.');
  }

  const trade = (body.trade || '').trim();
  const description = (body.description || '').trim();
  const location = (body.location || '').trim();
  if (!TRADES.includes(trade)) {
    return failure(400, `Choose one of the supported trades: ${TRADES.join(', ')}.`);
  }
  if (!description) return failure(400, 'Describe the work you want done.');
  if (description.length > 1000) return failure(400, 'Keep the description to 1000 characters or fewer.');
  if (!/^\d{5}$/.test(location)) return failure(400, 'Enter a 5 digit ZIP code, for example 16057.');

  const project = {
    id: nextId(db.projects),
    customerId: customer.id,
    trade,
    description,
    location,
    status: 'open',
    createdAt: new Date().toISOString(),
  };
  db.projects.push(project);
  saveDatabase(db);
  return jsonResponse(200, projectResponse(db, project));
}

function listProjects(db, params) {
  const customerId = params.get('customerId');
  const contractorId = params.get('openForContractorId');

  if (customerId) {
    const mine = db.projects
      .filter((project) => project.customerId === Number(customerId))
      .sort((a, b) => b.id - a.id);
    return jsonResponse(200, mine.map((project) => projectResponse(db, project)));
  }

  if (contractorId) {
    const contractor = db.users.find((user) => user.id === Number(contractorId));
    if (!contractor || contractor.role !== 'contractor') {
      return failure(400, 'Only contractor accounts can browse open projects.');
    }
    if (!contractor.trade) {
      return failure(400, 'Set your trade on your profile before browsing open projects.');
    }
    const open = db.projects
      .filter((project) => project.trade === contractor.trade && project.status === 'open')
      .sort((a, b) => b.id - a.id);
    return jsonResponse(200, open.map((project) => projectResponse(db, project)));
  }

  return failure(400, 'Pass either customerId or openForContractorId.');
}

function handleProjects(db, method, path, body, params) {
  if (path === '/api/project-requests') {
    if (method === 'POST') return openProject(db, body);
    if (method === 'GET') return listProjects(db, params);
    return null;
  }

  const detail = path.match(/^\/api\/project-requests\/(\d+)(\/matches|\/quotes)?$/);
  if (detail && method === 'GET') {
    const project = db.projects.find((item) => item.id === Number(detail[1]));
    if (!project) return failure(404, 'That project request no longer exists.');
    if (detail[2] === '/matches') {
      return jsonResponse(200, findMatches(db, project.trade, project.location, project.description));
    }
    if (detail[2] === '/quotes') return jsonResponse(200, []);
    return jsonResponse(200, projectResponse(db, project));
  }

  return null;
}

/** Quotes and favorites belong to other team members: empty lists for now. */
function handlePending(method, path) {
  if (!path.startsWith('/api/quotes') && !path.startsWith('/api/favorites')) return null;
  if (method === 'GET') {
    return /\/\d+$/.test(path) ? failure(404, 'That quote no longer exists.') : jsonResponse(200, []);
  }
  return failure(503, UNAVAILABLE);
}

// Signup sends multipart: the account is a JSON part named "account".
async function readBody(init) {
  if (!init || !init.body) return {};
  try {
    if (init.body instanceof FormData) {
      const account = init.body.get('account');
      return account ? JSON.parse(await account.text()) : {};
    }
    return JSON.parse(init.body);
  } catch {
    return {};
  }
}

async function handleDemoRequest(url, init) {
  const parsed = new URL(url);
  const method = ((init && init.method) || 'GET').toUpperCase();
  const path = parsed.pathname;
  const body = await readBody(init);

  const db = loadDatabase();
  const response = handleUsers(db, method, path, body)
    || handleMatch(db, method, path, parsed.searchParams)
    || handleRatings(db, method, path, body)
    || handleProjects(db, method, path, body, parsed.searchParams)
    || handlePending(method, path)
    || failure(404, 'Demo mode has no answer for that request yet.');

  return response;
}

/* ------------------------------------------------------------------ */
/* Install                                                             */
/* ------------------------------------------------------------------ */

function showDemoBanner() {
  if (typeof document === 'undefined' || document.getElementById('demo-banner')) return;

  const banner = document.createElement('div');
  banner.id = 'demo-banner';
  banner.setAttribute('role', 'status');
  banner.style.cssText = 'position:fixed;left:16px;bottom:16px;z-index:1000;display:flex;gap:12px;'
    + 'align-items:center;padding:8px 12px;border-radius:10px;font-size:14px;'
    + 'background:#E4EADF;color:#2B2A28;box-shadow:0 2px 8px rgba(43,42,40,0.15);';

  const label = document.createElement('span');
  label.textContent = 'Demo mode: backend not running. Data is saved in this browser.';

  const reset = document.createElement('button');
  reset.type = 'button';
  reset.textContent = 'Reset demo data';
  reset.style.cssText = 'cursor:pointer;border:1px solid #9A958C;border-radius:8px;'
    + 'background:#FFFFFF;padding:4px 8px;font:inherit;';
  reset.addEventListener('click', resetDemoData);

  banner.append(label, reset);
  document.body.appendChild(banner);
}

export function installDemoFallback() {
  if (typeof window === 'undefined' || window.__trademonDemoInstalled) return;
  window.__trademonDemoInstalled = true;

  const realFetch = window.fetch.bind(window);

  window.fetch = async (input, init) => {
    const url = typeof input === 'string' ? input : (input && input.url) || String(input);
    if (!url.startsWith(API_BASE)) return realFetch(input, init);

    // Matching and comparison must only use real backend results.
    const path = new URL(url).pathname;
    if (path.startsWith('/api/job-status') || path.startsWith('/api/scheduled-jobs')
      || path.startsWith('/api/contractor-schedule') || /^\/api\/quotes\/\d+\/accept$/.test(path)
      || path === '/api/match' || path.startsWith('/api/material-estimates')
      || path === '/api/users/login' || path === '/api/users/signup' || path === '/api/users/logout'
      || /^\/api\/project-requests\/[^/]+\/matches$/.test(path)) {
      return realFetch(input, init);
    }

    if (!demoActive) {
      try {
        return await realFetch(input, init);
      } catch (error) {
        // Only a network failure means "backend is off"; anything else is real.
        if (!(error instanceof TypeError)) throw error;
        demoActive = true;
        showDemoBanner();
      }
    }

    return handleDemoRequest(url, init);
  };
}
