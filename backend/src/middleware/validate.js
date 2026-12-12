const { badRequest } = require('../lib/errors');

// validate(schema, 'body' | 'query' | 'params') -> parsed data in req.valid[source]
// (Express 5 makes req.query read-only, so parsed values live in req.valid.)
module.exports = (schema, source = 'body') => (req, res, next) => {
  const result = schema.safeParse(req[source]);
  if (!result.success) {
    const details = result.error.issues.map((i) => ({
      field: i.path.join('.'),
      message: i.message,
    }));
    return next(badRequest('Validation failed', details));
  }
  req.valid = { ...req.valid, [source]: result.data };
  next();
};
