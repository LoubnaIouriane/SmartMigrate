import { Background, Controls, MarkerType, ReactFlow } from '@xyflow/react'
import '@xyflow/react/dist/style.css'
import { useMemo, useState } from 'react'
import type { Analysis } from '../types/models'

export function DependencyGraph({ analysis }: { analysis: Analysis }) {
  const [selection, setSelection] = useState('')
  const { nodes, edges } = useMemo(() => {
    const components = [...analysis.components].sort((a, b) => a.packageName.localeCompare(b.packageName))
    const columns = Math.max(1, Math.ceil(Math.sqrt(components.length)))
    return {
      nodes: components.map((c, i) => ({
        id: c.id, position: { x: i % columns * 240, y: Math.floor(i / columns) * 112 },
        data: { label: c.name },
        style: { width: 198, border: c.kind === 'SERVICE' ? '2px solid #16847d' : '1px solid #adbdc8', borderRadius: 8, overflowWrap: 'anywhere' as const },
      })),
      edges: analysis.edges.map(e => ({
        id: e.from + '>' + e.to, source: e.from, target: e.to,
        markerEnd: { type: MarkerType.ArrowClosed }, style: { stroke: '#567787', strokeWidth: 1.5 },
      })),
    }
  }, [analysis])
  return <div>
    <div className="graph" aria-label="Graphe des dépendances">
      <ReactFlow nodes={nodes} edges={edges} nodesDraggable={false} nodesConnectable={false}
        onNodeClick={(_, node) => setSelection(node.id)} onPaneClick={() => setSelection('')} fitView minZoom={0.04}>
        <Background color="#bfccd4"/><Controls showInteractive={false}/>
      </ReactFlow>
    </div>
    {selection && <p className="graph-selection"><strong>{selection}</strong> · {analysis.edges.filter(edge => edge.from === selection).length} sortante(s) · {analysis.edges.filter(edge => edge.to === selection).length} entrante(s)</p>}
  </div>
}
