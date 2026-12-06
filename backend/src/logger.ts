import type { FastifyLoggerOptions } from 'fastify';
import type { PinoLoggerOptions } from 'fastify/types/logger.js';

export const REDACT_PATHS = [
  'req.headers.authorization',
  'req.headers.cookie',
  'req.body.token',
  'req.body.inviteToken',
  'req.body.startsOn',
  'req.body.endsOn',
  'req.body.startDate',
  'req.body.supportRequest',
  'req.body.email',
  'req.body.note',
  'req.body.customTags',
  'req.body.moodMask',
  'req.body.symptomMask',
  'req.body.flow',
  'req.body.pain',
  'res.body.inviteToken',
  'res.body.supportRequest',
  '*.authorization',
  '*.token',
  '*.inviteToken',
  '*.startsOn',
  '*.endsOn',
  '*.startDate',
  '*.supportRequest',
  '*.email',
  '*.note',
  '*.customTags',
  '*.moodMask',
  '*.symptomMask',
  '*.logDate'
];

export function createLoggerOptions(
  level: 'fatal' | 'error' | 'warn' | 'info' | 'debug' | 'trace' | 'silent'
): FastifyLoggerOptions & PinoLoggerOptions {
  return {
    level,
    redact: {
      paths: REDACT_PATHS,
      censor: '[REDACTED]'
    },
    serializers: {
      req(request) {
        const pathOnly = request.url.split('?')[0] ?? request.url;
        return {
          method: request.method,
          url: pathOnly.replace(/\/v1\/daily-logs\/\d{4}-\d{2}-\d{2}/, '/v1/daily-logs/:date')
        };
      },
      res(reply) {
        return {
          statusCode: reply.statusCode
        };
      }
    }
  };
}
