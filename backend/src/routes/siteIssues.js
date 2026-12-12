const express = require('express');
const { z } = require('zod');

const prisma = require('../lib/prisma');
const validate = require('../middleware/validate');
const { requireAuth } = require('../middleware/auth');
const { listQuery, pageMeta } = require('../lib/query');
const { notFound } = require('../lib/errors');
const { SEVERITIES, ISSUE_STATUSES, issueInclude } = require('../lib/issues');

// Mounted at /api/sites/:siteId/issues
const router = express.Router({ mergeParams: true });

const siteParams = z.object({ siteId: z.coerce.number().int().positive() });

const createSchema = z.object({
  title: z.string().trim().min(1).max(255),
  description: z.string().trim().max(5000).nullish(),
  severity: z.enum(SEVERITIES).optional(),
});

const listSchema = listQuery(['createdAt', 'severity', 'status', 'title'], {
  status: z.enum(ISSUE_STATUSES).optional(),
  severity: z.enum(SEVERITIES).optional(),
});

async function ensureSite(siteId) {
  const site = await prisma.site.findUnique({ where: { id: siteId }, select: { id: true } });
  if (!site) throw notFound('Site not found');
}

// GET /api/sites/:siteId/issues - public
router.get('/', validate(siteParams, 'params'), validate(listSchema, 'query'), async (req, res) => {
  const { siteId } = req.valid.params;
  const { page, limit, sort, order, search, status, severity } = req.valid.query;
  await ensureSite(siteId);

  const where = { siteId };
  if (status) where.status = status;
  if (severity) where.severity = severity;
  if (search) {
    where.OR = [
      { title: { contains: search, mode: 'insensitive' } },
      { description: { contains: search, mode: 'insensitive' } },
    ];
  }
  const [total, data] = await Promise.all([
    prisma.issue.count({ where }),
    prisma.issue.findMany({
      where,
      include: issueInclude,
      orderBy: { [sort]: order },
      skip: (page - 1) * limit,
      take: limit,
    }),
  ]);
  res.json({ data, meta: pageMeta(page, limit, total) });
});

// POST /api/sites/:siteId/issues - any logged-in user can report an issue
router.post('/', requireAuth, validate(siteParams, 'params'), validate(createSchema), async (req, res) => {
  const { siteId } = req.valid.params;
  await ensureSite(siteId);
  const issue = await prisma.issue.create({
    data: { ...req.valid.body, siteId, authorId: req.user.id },
    include: issueInclude,
  });
  res.status(201).json({ data: issue });
});

module.exports = router;
