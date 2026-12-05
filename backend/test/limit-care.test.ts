import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { CARE_PRODUCTS_MAX_COUNT, filterCareProducts } from '../src/domain/care.js';
import type { CareProduct } from '../src/domain/types.js';

function makeProducts(categories: string[]): CareProduct[] {
  return categories.map((category, index) => ({
    id: `prod-${index + 1}`,
    name: `Product ${index + 1}`,
    packSize: '1 pc',
    category,
    url: `https://example.com/product/${index + 1}`
  }));
}

describe('domain/care filterCareProducts cap', () => {
  it('caps unfiltered products to four while preserving order', () => {
    const products = makeProducts(['chocolate', 'pads', 'heat', 'tea', 'balm', 'socks']);

    const result = filterCareProducts(products, []);

    assert.equal(CARE_PRODUCTS_MAX_COUNT, 4);
    assert.deepEqual(
      result.map((p) => p.id),
      ['prod-1', 'prod-2', 'prod-3', 'prod-4']
    );
  });

  it('caps products to four when hiddenCategories is omitted', () => {
    const products = makeProducts(['a', 'b', 'c', 'd', 'e']);

    const result = filterCareProducts(products);

    assert.deepEqual(
      result.map((p) => p.id),
      ['prod-1', 'prod-2', 'prod-3', 'prod-4']
    );
  });

  it('filters hidden categories first and caps the remaining items to four in order', () => {
    const products = makeProducts(['chocolate', 'pads', 'heat', 'tea', 'pads', 'balm', 'socks']);

    const result = filterCareProducts(products, [' PADS ']);

    assert.deepEqual(
      result.map((p) => p.id),
      ['prod-1', 'prod-3', 'prod-4', 'prod-6']
    );
  });

  it('returns fewer than four items in order when filtering leaves fewer than four', () => {
    const products = makeProducts(['chocolate', 'pads', 'heat', 'pads', 'tea']);

    const result = filterCareProducts(products, ['pads', 'chocolate']);

    assert.deepEqual(
      result.map((p) => p.id),
      ['prod-3', 'prod-5']
    );
  });
});
