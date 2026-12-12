const express = require('express');
const { z } = require('zod');

const prisma = require('../lib/prisma');
const validate = require('../middleware/validate');
const { requireAuth } = require('../middleware/auth');
const { listQuery, pageMeta } = require('../lib/query');
const { notFound, forbidden, badRequest } = require('../lib/errors');
const issuesRouter = require('./siteIssues');

const router = express.Router();

const STATUSES = ['ACTIVE', 'PAUSED', 'COMPLETED'];

const idParams = z.object({ id: z.coerce.number().int().positive() });

const siteFields = z.object({
  name: z.string().trim().min(1).max(255),
  address: z.string().trim().max(500).nullish(),
  city: z.string().trim().max(100).nullish(),
  status: z.enum(STATUSES).optional(),
  latitude: z.number().min(-90).max(90).nullish(),
  longitude: z.number().min(-180).max(180).nullish(),
});

// Coordinates only make sense as a pair.
const bothOrNeitherCoordinate = (v) => (v.latitude == null) === (v.longitude == null);
const coordinateMessage = { message: 'latitude and longitude must be provided together', path: ['latitude'] };

const createSchema = siteFields.refine(bothOrNeitherCoordinate, coordinateMessage);

const updateSchema = siteFields
  .partial()
  .refine((v) => Object.keys(v).length > 0, { message: 'Provide at least one field to update' })
  .refine(bothOrNeitherCoordinate, coordinateMessage);

const listSchema = listQuery(['createdAt', 'name', 'city', 'status'], {
  status: z.enum(STATUSES).optional(),
  city: z.string().trim().max(100).optional(),
  mine: z.enum(['true', 'false']).optional(),
});

const siteInclude = {
  owner: { select: { id: true, name: true } },
  _count: { select: { issues: true } },
};

const canManage = (user, site) => user && (user.role === 'ADMIN' || site.ownerId === user.id);

async function loadSite(id) {
  const site = await prisma.site.findUnique({ where: { id }, include: siteInclude });
  if (!site) throw notFound('Site not found');
  return site;
}

// GET /api/sites - public list with search / filter / sort / pagination
router.get('/', validate(listSchema, 'query'), async (req, res) => {
  const { page, limit, sort, order, search, status, city, mine } = req.valid.query;
  if (mine === 'true' && !req.user) throw badRequest('Log in to filter by your own sites');

  const where = {};
  if (status) where.status = status;
  if (city) where.city = { equals: city, mode: 'insensitive' };
  if (mine === 'true') where.ownerId = req.user.id;
  if (search) {
    where.OR = [
      { name: { contains: search, mode: 'insensitive' } },
      { address: { contains: search, mode: 'insensitive' } },
      { city: { contains: search, mode: 'insensitive' } },
    ];
  }

  const [total, data] = await Promise.all([
    prisma.site.count({ where }),
    prisma.site.findMany({
      where,
      include: siteInclude,
      orderBy: { [sort]: order },
      skip: (page - 1) * limit,
      take: limit,
    }),
  ]);
  res.json({ data, meta: pageMeta(page, limit, total) });
});

// GET /api/sites/stats - counts of own sites by status and open issues (before /:id)
router.get('/stats', requireAuth, async (req, res) => {
  const [byStatus, openIssues] = await Promise.all([
    prisma.site.groupBy({ by: ['status'], where: { ownerId: req.user.id }, _count: { _all: true } }),
    prisma.issue.count({ where: { site: { ownerId: req.user.id }, status: { not: 'RESOLVED' } } }),
  ]);
  const sites = Object.fromEntries(STATUSES.map((s) => [s, 0]));
  byStatus.forEach((r) => (sites[r.status] = r._count._all));
  res.json({ data: { sites, totalSites: Object.values(sites).reduce((a, b) => a + b, 0), openIssues } });
});

// GET /api/sites/:id - public
router.get('/:id', validate(idParams, 'params'), async (req, res) => {
  const site = await loadSite(req.valid.params.id);
  res.json({ data: site });
});

// POST /api/sites
router.post('/', requireAuth, validate(createSchema), async (req, res) => {
  const site = await prisma.site.create({
    data: { ...req.valid.body, ownerId: req.user.id },
    include: siteInclude,
  });
  res.status(201).json({ data: site });
});

// PUT /api/sites/:id - owner or admin
router.put('/:id', requireAuth, validate(idParams, 'params'), validate(updateSchema), async (req, res) => {
  const existing = await loadSite(req.valid.params.id);
  if (!canManage(req.user, existing)) throw forbidden('Only the owner can edit this site');
  const site = await prisma.site.update({
    where: { id: existing.id },
    data: req.valid.body,
    include: siteInclude,
  });
  res.json({ data: site });
});

// DELETE /api/sites/:id - owner or admin
router.delete('/:id', requireAuth, validate(idParams, 'params'), async (req, res) => {
  const existing = await loadSite(req.valid.params.id);
  if (!canManage(req.user, existing)) throw forbidden('Only the owner can delete this site');
  await prisma.site.delete({ where: { id: existing.id } });
  res.status(204).end();
});

// /api/sites/:siteId/issues (list + create)
router.use('/:siteId/issues', issuesRouter);

module.exports = router;
