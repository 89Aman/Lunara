import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { describe, it } from 'node:test';
import { isValidLocalDate, addDays, diffDays } from '../src/domain/date.js';
import { computeForecast, toPartnerForecast, type OwnerForecast } from '../src/domain/forecast.js';

interface ForecastFixture {
  name: string;
  starts: string[];
  expected: OwnerForecast;
}

const fixtures = JSON.parse(
  readFileSync(new URL('../../test/fixtures/forecast-fixtures.json', import.meta.url), 'utf8')
) as ForecastFixture[];

describe('domain/date', () => {
  it('validates leap years and rejects invalid calendar dates', () => {
    assert.equal(isValidLocalDate('2024-02-29'), true);
    assert.equal(isValidLocalDate('2025-02-29'), false);
    assert.equal(isValidLocalDate('2026-04-31'), false);
    assert.equal(isValidLocalDate('2026-13-01'), false);
    assert.equal(isValidLocalDate('2026-01-01'), true);
  });

  it('performs timezone-independent date arithmetic across leap days', () => {
    assert.equal(diffDays('2024-03-01', '2024-02-28'), 2);
    assert.equal(diffDays('2025-03-01', '2025-02-28'), 1);
    assert.equal(addDays('2024-02-28', 1), '2024-02-29');
    assert.equal(addDays('2025-02-28', 1), '2025-03-01');
  });
});

describe('domain/forecast', () => {
  for (const fixture of fixtures) {
    it(`matches synthetic fixture: ${fixture.name}`, () => {
      const actual = computeForecast(fixture.starts);
      assert.deepEqual(actual, fixture.expected);
    });
  }

  it('recomputes accurately after edits and deletions', () => {
    const initial = computeForecast(['2026-01-01', '2026-01-29', '2026-02-26', '2026-03-26']);
    assert.equal(initial.status, 'ready');
    assert.equal(initial.predictedStartOn, '2026-04-23');

    // Deleting one start drops below 4 starts -> insufficient history.
    const afterDelete = computeForecast(['2026-01-01', '2026-01-29', '2026-02-26']);
    assert.equal(afterDelete.status, 'insufficient_history');
    assert.equal(afterDelete.startsNeeded, 1);

    // Editing latest start immediately shifts prediction.
    const afterEdit = computeForecast(['2026-01-01', '2026-01-29', '2026-02-26', '2026-03-28']);
    assert.equal(afterEdit.status, 'ready');
    assert.equal(afterEdit.latestStartOn, '2026-03-28');
    assert.equal(afterEdit.predictedStartOn, '2026-04-25');
    assert.equal(afterEdit.windowStartOn, '2026-04-25');
    assert.equal(afterEdit.windowEndOn, '2026-04-27');
  });

  it('strips historical latestStartOn when projecting to partner forecast', () => {
    const ownerForecast = computeForecast([
      '2026-01-01',
      '2026-01-29',
      '2026-02-26',
      '2026-03-26'
    ]);
    const partnerForecast = toPartnerForecast(ownerForecast);
    assert.equal(partnerForecast.status, 'ready');
    assert.equal('latestStartOn' in partnerForecast, false);
    assert.equal(partnerForecast.predictedStartOn, '2026-04-23');
  });
});
