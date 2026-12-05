export type Stage = 'IMPORTED' | 'ANALYZED' | 'PLANNED' | 'APPROVED' | 'TRANSFORMING' | 'GENERATED' | 'VALIDATING' | 'VALIDATED' | 'FAILED'
export type Project = { id: string; name: string; source: 'ZIP' | 'GIT'; stage: Stage }
export type Component = { id: string; name: string; packageName: string; kind: string; file: string; annotations: string[]; imports: string[]; bootstrap: boolean; interfaceType: boolean }
export type Edge = { from: string; to: string; relation: string; weight: number }
export type Analysis = { components: Component[]; edges: Edge[]; notes: string[] }
export type Group = { name: string; components: string[] }
export type Plan = { groups: Group[]; approved: boolean; crossings: Edge[]; internalWeight: number; crossWeight: number }
export type Job = { status: Stage; message: string; runId: string | null; services: string[]; notes: string[] }
export type Report = { notes: string[]; builds: { service: string; status: 'FAILED' | 'TIMEOUT' | 'PASSED' | 'UNAVAILABLE'; log: string }[] }

export const stageLabel: Record<Stage, string> = {
  IMPORTED: 'Importé', ANALYZED: 'Analysé', PLANNED: 'À valider', APPROVED: 'Validé',
  TRANSFORMING: 'Transformation', GENERATED: 'Généré', VALIDATING: 'Compilation', VALIDATED: 'Rapport disponible', FAILED: 'Échec',
}
