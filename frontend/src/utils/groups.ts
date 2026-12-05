import type { Group } from '../types/models'

export function moveComponent(groups: Group[], component: string, destination: number) {
  return groups.map((group, index) => {
    const components = group.components.filter(id => id !== component)
    if (index === destination) components.push(component)
    return { ...group, components }
  })
}
