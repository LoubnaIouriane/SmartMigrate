import { describe, expect, it } from 'vitest'
import { moveComponent } from './groups'

describe('moveComponent', () => {
  it('déplace une classe sans modifier le découpage source', () => {
    const input = [{ name: 'billing', components: ['Bill', 'Quote'] }, { name: 'shipment', components: ['Parcel'] }]
    expect(moveComponent(input, 'Quote', 1)).toEqual([
      { name: 'billing', components: ['Bill'] }, { name: 'shipment', components: ['Parcel', 'Quote'] },
    ])
    expect(input[0].components).toEqual(['Bill', 'Quote'])
  })
})
