import { ArrowUpRight, FolderArchive, Layers3, ScrollText } from 'lucide-react'
import { Link } from 'react-router-dom'
import { projects } from '../api/projects'
import { ActionLink, Feedback, Header, Status } from '../components/common'
import { useLoad } from '../hooks/useAsync'

export default function DashboardPage() {
  const { value, error } = useLoad(projects.list)
  const stats = value && [
    { label: 'Projets importés', value: value.length, icon: FolderArchive },
    { label: 'Projets analysés', value: value.filter(p => p.stage !== 'IMPORTED').length, icon: Layers3 },
    { label: 'Rapports disponibles', value: value.filter(p => p.stage === 'VALIDATED').length, icon: ScrollText },
  ]
  return <>
    <Header title="Projets" description="Retrouvez vos imports et reprenez une migration." action={<ActionLink to="/import">Nouvel import</ActionLink>}/>
    <Feedback error={error} busy={!value && !error}/>
    {stats && <div className="feature-grid">{stats.map(({ label, value, icon: Icon }) => <div className="panel stat" key={label}><Icon size={22}/><strong>{value}</strong><span>{label}</span></div>)}</div>}
    {value && <section className="panel">
      <h2>Historique des projets</h2>
      {value.length === 0 ? <p>Aucun projet importé.</p> : <div className="table-wrap"><table>
        <thead><tr><th>Projet</th><th>Source</th><th>État</th><th>Accès</th></tr></thead>
        <tbody>{value.map(p => <tr key={p.id}><td>{p.name}</td><td>{p.source}</td><td><Status stage={p.stage}/></td>
          <td><Link className="inline-link" to={`/projets/${p.id}/analyse`}>Ouvrir <ArrowUpRight size={15}/></Link></td></tr>)}</tbody>
      </table></div>}
    </section>}
  </>
}
