import { Routes, Route } from 'react-router-dom';
import RolePicker from './pages/RolePicker';
import Signup from './pages/Signup';
import Login from './pages/Login';
import Welcome from './pages/Welcome';
import FindMatches from './pages/FindMatches';

function App() {
  return (
    <Routes>
      <Route path="/" element={<RolePicker />} />
      <Route path="/signup/:role" element={<Signup />} />
      <Route path="/login/:role" element={<Login />} />
      <Route path="/welcome" element={<Welcome />} />
      <Route path="/find-matches" element={<FindMatches />} />
    </Routes>
  );
}

export default App;