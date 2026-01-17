import { Routes, Route, Link } from 'react-router-dom'
import './App.css'
import RoutePlannerPage from './pages/RoutePlannerPage'
import NotesPage from './pages/NotesPage'
import FileManagerPage from './pages/FileManagerPage'
import OcrPage from './pages/OcrPage'
import ClientPage from './pages/ClientPage'
import DispatcherPage from './pages/DispatcherPage'
import ExecutorPage from './pages/ExecutorPage'

function App() {
  return (
    <div className="app">
      <nav className="navbar">
        <div className="nav-container">
          <h1 className="nav-title">Система заявок</h1>
          <div className="nav-links">
            {/* Основные роли */}
            <Link to="/" className="nav-link" style={{ backgroundColor: 'rgba(255,152,0,0.2)' }}>Клиент</Link>
            <Link to="/dispatcher" className="nav-link" style={{ backgroundColor: 'rgba(33,150,243,0.2)' }}>Диспетчер</Link>
            <Link to="/executor" className="nav-link" style={{ backgroundColor: 'rgba(156,39,176,0.2)' }}>Исполнитель</Link>
            {/* Утилиты */}
            <span style={{ borderLeft: '1px solid #555', marginLeft: '0.5rem', paddingLeft: '1rem' }} />
            <Link to="/routes" className="nav-link">Маршруты</Link>
            <Link to="/notes" className="nav-link">Заметки</Link>
          </div>
        </div>
      </nav>
      <main className="main-content">
        <Routes>
          {/* Основные страницы */}
          <Route path="/" element={<ClientPage />} />
          <Route path="/dispatcher" element={<DispatcherPage />} />
          <Route path="/executor" element={<ExecutorPage />} />
          {/* Утилиты */}
          <Route path="/routes" element={<RoutePlannerPage />} />
          <Route path="/notes" element={<NotesPage />} />
          <Route path="/files" element={<FileManagerPage />} />
          <Route path="/ocr" element={<OcrPage />} />
        </Routes>
      </main>
    </div>
  )
}

export default App
