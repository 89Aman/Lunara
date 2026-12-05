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
  'res.body.inviteToken',
  'res.body.supportRequest',
  '*.authorization',
  '*.token',
  '*.inviteToken',
  '*.startsOn',
  '*.endsOn',
  '*.startDate',
  '*.supportRequest',
  '*.email'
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
        return {
          method: request.method,
          url: request.url.split('?')[0] ?? request.url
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
