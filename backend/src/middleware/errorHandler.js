const { AppError } = require('../lib/errors');

function notFoundHandler(req, res) {
  res.status(404).json({ error: { message: `Route ${req.method} ${req.path} not found` } });
}

// eslint-disable-next-line no-unused-vars
function errorHandler(err, req, res, next) {
  if (err instanceof AppError) {
    return res.status(err.status).json({ error: { message: err.message, details: err.details } });
  }
  if (err.type === 'entity.parse.failed') {
    return res.status(400).json({ error: { message: 'Malformed JSON body' } });
  }
  if (err.code === 'P2002') {
    return res.status(409).json({ error: { message: 'A record with this value already exists' } });
  }
  if (err.code === 'P2025') {
    return res.status(404).json({ error: { message: 'Record not found' } });
  }
  console.error(err);
  res.status(500).json({ error: { message: 'Internal server error' } });
}

module.exports = { notFoundHandler, errorHandler };
