import { Boxes, FolderOpen, Menu, Plus } from 'lucide-react'
import { Link, NavLink, Route, Routes } from 'react-router-dom'
import { ProjectLayout } from './components/common'
import HomePage from './pages/HomePage'
import DashboardPage from './pages/DashboardPage'
import ProjectImportPage from './pages/ProjectImportPage'
import AnalysisPage from './pages/AnalysisPage'
import DecompositionPage from './pages/DecompositionPage'
import ResultsPage from './pages/ResultsPage'

export default function App() {
  return <>
    <a className="skip-link" href="#main">Aller au contenu</a>
    <div className="app-shell">
      <aside className="sidebar">
        <Link className="brand" to="/"><span><Boxes size={24}/></span>SmartMigrate</Link>
        <nav aria-label="Navigation principale">
          <NavLink to="/" end><Menu size={18}/>Accueil</NavLink>
          <NavLink to="/projets"><FolderOpen size={18}/>Projets</NavLink>
          <NavLink to="/import"><Plus size={18}/>Importer</NavLink>
        </nav>
        <a className="api-link" href="/swagger-ui/index.html">Documentation API ↗</a>
      </aside>
      <main id="main" tabIndex={-1}>
        <Routes>
          <Route index element={<HomePage/>}/>
          <Route path="projets" element={<DashboardPage/>}/>
          <Route path="import" element={<ProjectImportPage/>}/>
          <Route path="projets/:id" element={<ProjectLayout/>}>
            <Route path="analyse" element={<AnalysisPage/>}/>
            <Route path="decoupage" element={<DecompositionPage/>}/>
            <Route path="resultats" element={<ResultsPage/>}/>
          </Route>
          <Route path="*" element={<section className="panel"><h1>Page introuvable</h1><Link to="/">Retour à l’accueil</Link></section>}/>
        </Routes>
      </main>
    </div>
  </>
}
